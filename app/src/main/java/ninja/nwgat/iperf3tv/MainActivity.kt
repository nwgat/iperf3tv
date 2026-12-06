package ninja.nwgat.iperf3tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val GITHUB_URL = "https://github.com/nwgat/iperf3tv"
    }

    private lateinit var rootLayout: LinearLayout
    private lateinit var titleTextView: TextView
    private lateinit var serverIpEditText: EditText
    private lateinit var argsEditText: EditText
    private lateinit var modeButton: Button
    private lateinit var noLimitButton: Button
    private lateinit var startButton: Button
    private lateinit var themeButton: Button
    private lateinit var saveLogButton: Button
    private lateinit var aboutButton: Button
    private lateinit var logTextView: TextView
    private lateinit var liveProgressTextView: TextView
    private lateinit var logScrollView: ScrollView
    private lateinit var networkIconTextView: TextView

    private var isRunning = false
    private var isDownloadMode = true
    private var isLightTheme = false
    private val timeoutOptions = listOf(10, 60, 120, 0)
    private var timeoutIndex = 0
    private var process: Process? = null

    // RAM Optimization: Only keep the last 150 lines of logs to prevent OOM errors
    private val logBuffer = ArrayDeque<String>(150)

    private val saveLogLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            saveLogToUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rootLayout = findViewById(R.id.rootLayout)
        titleTextView = findViewById(R.id.titleTextView)
        serverIpEditText = findViewById(R.id.serverIpEditText)
        argsEditText = findViewById(R.id.argsEditText)
        modeButton = findViewById(R.id.modeButton)
        noLimitButton = findViewById(R.id.noLimitButton)
        startButton = findViewById(R.id.startButton)
        themeButton = findViewById(R.id.themeButton)
        saveLogButton = findViewById(R.id.saveLogButton)
        aboutButton = findViewById(R.id.aboutButton)
        logTextView = findViewById(R.id.logTextView)
        liveProgressTextView = findViewById(R.id.liveProgressTextView)
        logScrollView = findViewById(R.id.logScrollView)
        networkIconTextView = findViewById(R.id.networkIconTextView)

        val prefs = getSharedPreferences("iperf3tv_prefs", Context.MODE_PRIVATE)
        isLightTheme = prefs.getBoolean("is_light_theme", false)
        applyTheme()

        setupNetworkListener()

        modeButton.text = "↓ Download"
        updateTimeoutButtonText()

        themeButton.setOnClickListener {
            isLightTheme = !isLightTheme
            prefs.edit().putBoolean("is_light_theme", isLightTheme).apply()
            applyTheme()
        }

        saveLogButton.setOnClickListener {
            openSaveLogDialog()
        }

        aboutButton.setOnClickListener {
            showAboutDialog()
        }

        modeButton.setOnClickListener {
            isDownloadMode = !isDownloadMode
            if (isDownloadMode) {
                modeButton.text = "↓ Download"
            } else {
                modeButton.text = "↑ Upload"
            }
        }

        noLimitButton.setOnClickListener {
            timeoutIndex = (timeoutIndex + 1) % timeoutOptions.size
            updateTimeoutButtonText()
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

    private fun applyTheme() {
        if (isLightTheme) {
            rootLayout.setBackgroundColor(Color.parseColor("#FFFFFF"))
            titleTextView.setTextColor(Color.parseColor("#111111"))
            networkIconTextView.setTextColor(Color.parseColor("#444444"))
            serverIpEditText.setBackgroundColor(Color.parseColor("#EEEEEE"))
            serverIpEditText.setTextColor(Color.parseColor("#111111"))
            serverIpEditText.setHintTextColor(Color.parseColor("#666666"))
            argsEditText.setBackgroundColor(Color.parseColor("#EEEEEE"))
            argsEditText.setTextColor(Color.parseColor("#111111"))
            argsEditText.setHintTextColor(Color.parseColor("#666666"))
            liveProgressTextView.setTextColor(Color.parseColor("#0066CC"))
            logScrollView.setBackgroundColor(Color.parseColor("#F5F5F5"))
            logTextView.setTextColor(Color.parseColor("#111111"))
            themeButton.text = "🌙 Dark"
        } else {
            rootLayout.setBackgroundColor(Color.parseColor("#1E1E1E"))
            titleTextView.setTextColor(Color.parseColor("#FFFFFF"))
            networkIconTextView.setTextColor(Color.parseColor("#AAAAAA"))
            serverIpEditText.setBackgroundColor(Color.parseColor("#333333"))
            serverIpEditText.setTextColor(Color.parseColor("#FFFFFF"))
            serverIpEditText.setHintTextColor(Color.parseColor("#AAAAAA"))
            argsEditText.setBackgroundColor(Color.parseColor("#333333"))
            argsEditText.setTextColor(Color.parseColor("#FFFFFF"))
            argsEditText.setHintTextColor(Color.parseColor("#AAAAAA"))
            liveProgressTextView.setTextColor(Color.parseColor("#00FFFF"))
            logScrollView.setBackgroundColor(Color.parseColor("#000000"))
            logTextView.setTextColor(Color.parseColor("#00FF00"))
            themeButton.text = "☀️ White"
        }
    }

    private fun openSaveLogDialog() {
        if (logBuffer.isEmpty()) {
            Toast.makeText(this, "No logs to save.", Toast.LENGTH_SHORT).show()
            return
        }
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "iperf3tv-log-$timestamp.txt"
        try {
            saveLogLauncher.launch(fileName)
        } catch (e: ActivityNotFoundException) {
            saveLogFallback(fileName)
        }
    }

    private fun saveLogToUri(uri: Uri) {
        try {
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(logBuffer.joinToString("\n").toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Log saved.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to save log: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveLogFallback(fileName: String) {
        try {
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            dir.mkdirs()
            val file = File(dir, fileName)
            file.writeText(logBuffer.joinToString("\n"), Charsets.UTF_8)
            Toast.makeText(this, "Saved to ${file.absolutePath}", Toast.LENGTH_LONG).show()
            appendLog("Log saved to: ${file.absolutePath}")
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to save log: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showAboutDialog() {
        val versionName = getAppVersionName()
        AlertDialog.Builder(this)
            .setTitle("About iPerf3 TV")
            .setMessage("iPerf3 TV v$versionName\n\nAndroid TV & Android client for iPerf3.\n\nGitHub:\n$GITHUB_URL")
            .setPositiveButton("Open GitHub") { _, _ ->
                openGitHubUrl()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openGitHubUrl() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL))
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No browser found. Visit $GITHUB_URL", Toast.LENGTH_LONG).show()
        }
    }

    private fun getAppVersionName(): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            packageInfo.versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }

    private fun updateTimeoutButtonText() {
        val seconds = timeoutOptions[timeoutIndex]
        noLimitButton.text = if (seconds == 0) {
            "♾️ Unlimited"
        } else {
            "⏱️ ${seconds}s"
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

                val timeoutSeconds = timeoutOptions[timeoutIndex]
                command.add("-t")
                command.add(timeoutSeconds.toString())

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
