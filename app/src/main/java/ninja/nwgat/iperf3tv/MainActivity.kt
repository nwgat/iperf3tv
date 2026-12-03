package ninja.nwgat.iperf3tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

class MainActivity : AppCompatActivity() {

    private lateinit var serverIpEditText: EditText
    private lateinit var argsEditText: EditText
    private lateinit var modeButton: Button
    private lateinit var noLimitButton: Button
    private lateinit var startButton: Button
    private lateinit var logTextView: TextView
    private lateinit var liveProgressTextView: TextView
    private lateinit var logScrollView: ScrollView
    private lateinit var networkIconTextView: TextView

    private var isRunning = false
    private var isDownloadMode = true
    private var isNoLimit = false
    private var process: Process? = null

    // RAM Optimization: Only keep the last 150 lines of logs to prevent OOM errors
    private val logBuffer = ArrayDeque<String>(150)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        serverIpEditText = findViewById(R.id.serverIpEditText)
        argsEditText = findViewById(R.id.argsEditText)
        modeButton = findViewById(R.id.modeButton)
        noLimitButton = findViewById(R.id.noLimitButton)
        startButton = findViewById(R.id.startButton)
        logTextView = findViewById(R.id.logTextView)
        liveProgressTextView = findViewById(R.id.liveProgressTextView)
        logScrollView = findViewById(R.id.logScrollView)
        networkIconTextView = findViewById(R.id.networkIconTextView)

        setupNetworkListener()

        modeButton.text = "↓ Download"
        noLimitButton.text = "⏱️ 10s"

        modeButton.setOnClickListener {
            isDownloadMode = !isDownloadMode
            if (isDownloadMode) {
                modeButton.text = "↓ Download"
            } else {
                modeButton.text = "↑ Upload"
            }
        }

        noLimitButton.setOnClickListener {
            isNoLimit = !isNoLimit
            if (isNoLimit) {
                noLimitButton.text = "♾️ Unlimited"
            } else {
                noLimitButton.text = "⏱️ 10s"
            }
        }

        startButton.setOnClickListener {
            if (isRunning) {
                stopIperfTest()
            } else {
                val ip = serverIpEditText.text.toString().trim()
                if (ip.isNotEmpty()) {
                    startIperfTest(ip)
                } else {
                    appendLog("Error: Please enter a valid Server IP address.")
                }
            }
        }
    }

    private fun setupNetworkListener() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder().build()

        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                super.onCapabilitiesChanged(network, networkCapabilities)
                updateNetworkUI(networkCapabilities)
            }
            override fun onLost(network: Network) {
                super.onLost(network)
                runOnUiThread { networkIconTextView.text = "❌ Offline" }
            }
        })

        cm.activeNetwork?.let { network ->
            cm.getNetworkCapabilities(network)?.let { updateNetworkUI(it) }
        } ?: runOnUiThread { networkIconTextView.text = "❌ Offline" }
    }

    private fun updateNetworkUI(capabilities: NetworkCapabilities) {
        runOnUiThread {
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                networkIconTextView.text = "🛜 WiFi"
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                networkIconTextView.text = "🔌 Ethernet"
            } else {
                networkIconTextView.text = "📱 Cell/Other"
            }
        }
    }

    private fun startIperfTest(serverIp: String) {
        isRunning = true
        startButton.text = "Stop Test"
        logBuffer.clear()
        logTextView.text = ""
        liveProgressTextView.text = "Status: Connecting..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val iperfFile = File(applicationInfo.nativeLibraryDir, "libiperf3.so")

                if (!iperfFile.exists() || iperfFile.length() < 10000) {
                    withContext(Dispatchers.Main) {
                        appendLog("FATAL ERROR: Binary not found or corrupted.")
                        resetUiState()
                    }
                    return@launch
                }

                val command = mutableListOf(iperfFile.absolutePath, "-c", serverIp, "-f", "m", "--forceflush")

                // Server sends to Client (Download mode)
                if (isDownloadMode) {
                    command.add("-R")
                }

                if (isNoLimit) {
                    command.add("-t")
                    command.add("0")
                }

                val customArgs = argsEditText.text.toString().trim()
                if (customArgs.isNotBlank()) {
                    command.addAll(customArgs.split("\\s+".toRegex()))
                }

                val processBuilder = ProcessBuilder(command)
                processBuilder.redirectErrorStream(true)
                process = processBuilder.start()

                val reader = BufferedReader(InputStreamReader(process!!.inputStream))
                var line: String?

                while (reader.readLine().also { line = it } != null) {
                    val safeLine = line!!
                    withContext(Dispatchers.Main) {
                        appendLog(safeLine)

                        if (safeLine.contains("sec") && safeLine.contains("bits/sec")) {
                            val cleaned = safeLine.replace(Regex(".*\\]\\s*"), "").trim()
                            liveProgressTextView.text = "Live: $cleaned"
                        }
                    }
                }

                val exitCode = process!!.waitFor()
                withContext(Dispatchers.Main) {
                    liveProgressTextView.text = "Status: Finished"
                    resetUiState()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    appendLog("Execution Error: ${e.message}")
                    liveProgressTextView.text = "Status: Error"
                    resetUiState()
                }
            }
        }
    }

    private fun stopIperfTest() {
        if (process != null) {
            process?.destroy()
            liveProgressTextView.text = "Status: Aborted"
        }
        resetUiState()
    }

    private fun resetUiState() {
        isRunning = false
        startButton.text = "Start Test"
    }

    private fun appendLog(message: String) {
        if (logBuffer.size >= 150) {
            logBuffer.removeFirst()
        }
        logBuffer.addLast(message)
        logTextView.text = logBuffer.joinToString("\n")
        logScrollView.post {
            logScrollView.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopIperfTest()
    }
}
