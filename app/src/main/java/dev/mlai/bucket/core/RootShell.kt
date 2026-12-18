package dev.mlai.bucket.core

import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RootException(val title: String = "Root access unavailable", message: String) : Exception(message)

data class ShellResult(val code: Int, val output: String)

fun interface ShellRunner {
    fun run(script: String, timeoutSeconds: Long): ShellResult
}

class RootShell : ShellRunner {
    override fun run(script: String, timeoutSeconds: Long): ShellResult {
        val process = try {
            ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        } catch (_: Exception) {
            throw RootException("Root access unavailable", "Install or enable Magisk, KernelSU or APatch, then retry.")
        }
        val reader = Executors.newSingleThreadExecutor()
        try {
            process.outputStream.close()
            val output = reader.submit<String> { readBounded(process.inputStream) }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw RootException("Root request timed out", "Check your root manager and grant Bucket access, then refresh.")
            }
            return ShellResult(process.exitValue(), output.get(5, TimeUnit.SECONDS))
        } catch (e: RootException) {
            throw e
        } catch (_: Exception) {
            process.destroyForcibly()
            throw RootException("Root command interrupted", "The command could not finish. Refresh to read the current device state.")
        } finally {
            reader.shutdownNow()
            process.inputStream.close()
            process.destroy()
        }
    }

    private fun readBounded(stream: InputStream): String {
        val text = StringBuilder()
        stream.bufferedReader().use { reader ->
            val buffer = CharArray(4096)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                val remaining = 2_000_000 - text.length
                if (remaining > 0) text.append(buffer, 0, minOf(count, remaining))
            }
        }
        return text.toString()
    }
}
