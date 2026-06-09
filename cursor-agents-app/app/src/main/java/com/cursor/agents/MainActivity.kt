package com.cursor.agents

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.cursor.agents.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var projectStore: ProjectStore
    private lateinit var projectAdapter: ProjectAdapter
    private var pageLoadFailed = false
    private var currentUrl: String = ""

    companion object {
        private const val HAPP_PACKAGE = "com.happproxy"
        private const val URL_HOME = "https://cursor.com/agents"
        private const val JS_INTERFACE = "CursorAgentsApp"
        private const val EXTRACT_TITLE_JS = """
            (function() {
                var title = document.title || '';
                title = title.replace(/\s*[-|–]\s*Cursor.*$/i, '').trim();
                if (!title) {
                    var heading = document.querySelector('h1, h2, [data-testid*="title"]');
                    if (heading) title = heading.textContent.trim();
                }
                return title || '';
            })();
        """
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        projectStore = ProjectStore(this)

        setupDrawer()
        setupWebView()
        setupActions()
        setupBackNavigation()

        if (!isNetworkAvailable()) {
            showError(getString(R.string.offline_message))
        } else {
            binding.webView.loadUrl(URL_HOME)
        }
    }

    private fun setupDrawer() {
        projectAdapter = ProjectAdapter { project ->
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            binding.webView.loadUrl(project.url)
        }
        binding.drawer.projectsList.layoutManager = LinearLayoutManager(this)
        binding.drawer.projectsList.adapter = projectAdapter
        binding.drawer.btnNewProject.setOnClickListener { openNewProject() }
        refreshProjectsList()
    }

    private fun setupWebView() {
        binding.webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            mediaPlaybackRequiresUserGesture = false
            userAgentString = userAgentString.replace("; wv)", ")")
        }

        binding.webView.setBackgroundColor(
            ContextCompat.getColor(this, R.color.app_bg)
        )

        binding.webView.addJavascriptInterface(ProjectBridge(), JS_INTERFACE)
        binding.webView.webChromeClient = WebChromeClient()

        binding.webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                pageLoadFailed = false
                binding.errorOverlay.visibility = View.GONE
                currentUrl = url.orEmpty()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!pageLoadFailed) {
                    binding.errorOverlay.visibility = View.GONE
                }
                url?.let { saveCurrentProject(it) }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    pageLoadFailed = true
                    val description = error?.description?.toString()
                        ?: getString(R.string.error_title)
                    showError(description)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    if (url.contains("cursor.com") || url.contains("cursor.sh")) {
                        return false
                    }
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    return true
                }
                return false
            }
        }
    }

    private fun setupActions() {
        binding.btnRetry.setOnClickListener {
            if (!isNetworkAvailable()) {
                Toast.makeText(this, getString(R.string.offline_message), Toast.LENGTH_SHORT).show()
            }
            pageLoadFailed = false
            binding.errorOverlay.visibility = View.GONE
            binding.webView.reload()
        }
        binding.btnOpenHapp.setOnClickListener { openHappApp() }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    binding.drawerLayout.isDrawerOpen(GravityCompat.START) -> {
                        binding.drawerLayout.closeDrawer(GravityCompat.START)
                    }
                    binding.webView.canGoBack() -> binding.webView.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun openNewProject() {
        binding.drawerLayout.closeDrawer(GravityCompat.START)
        binding.webView.loadUrl(URL_HOME)
    }

    private fun saveCurrentProject(url: String) {
        if (!isAgentsUrl(url) || isHomeUrl(url)) return

        binding.webView.evaluateJavascript(EXTRACT_TITLE_JS) { result ->
            val title = parseJsString(result).ifBlank { fallbackTitle(url) }
            projectStore.save(
                Project(
                    id = url,
                    title = title,
                    url = url,
                    lastVisited = System.currentTimeMillis()
                )
            )
            runOnUiThread { refreshProjectsList() }
        }
    }

    private fun refreshProjectsList() {
        val projects = projectStore.getAll()
        projectAdapter.submitList(projects)
        val isEmpty = projects.isEmpty()
        binding.drawer.emptyProjects.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.drawer.projectsList.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun parseJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return raw.trim('"')
            .replace("\\\"", "\"")
            .replace("\\n", " ")
            .trim()
    }

    private fun fallbackTitle(url: String): String {
        val path = Uri.parse(url).path?.trim('/') ?: return getString(R.string.project_untitled)
        val segment = path.substringAfterLast('/')
        return segment.ifBlank { getString(R.string.project_untitled) }
    }

    private fun isAgentsUrl(url: String): Boolean {
        return url.contains("cursor.com/agents") || url.contains("cursor.sh/agents")
    }

    private fun isHomeUrl(url: String): Boolean {
        val path = Uri.parse(url).path?.trim('/') ?: ""
        return path == "agents" || path.isEmpty()
    }

    private fun showError(message: String? = null) {
        binding.errorOverlay.visibility = View.VISIBLE
        binding.errorMessage.text = message ?: getString(R.string.error_message)
        updateHappButton()
    }

    private fun updateHappButton() {
        val isInstalled = isAppInstalled(HAPP_PACKAGE)
        binding.btnOpenHapp.text = if (isInstalled) {
            getString(R.string.btn_open_happ)
        } else {
            getString(R.string.btn_install_happ)
        }
    }

    private fun openHappApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(HAPP_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } else {
            val storeIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(getString(R.string.happ_play_store))
            )
            startActivity(storeIntent)
        }
    }

    private fun isAppInstalled(packageName: String): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    inner class ProjectBridge {
        @JavascriptInterface
        fun onProjectTitle(title: String, url: String) {
            if (!isAgentsUrl(url) || isHomeUrl(url)) return
            val cleanTitle = title.trim().ifBlank { fallbackTitle(url) }
            projectStore.save(
                Project(
                    id = url,
                    title = cleanTitle,
                    url = url,
                    lastVisited = System.currentTimeMillis()
                )
            )
            runOnUiThread { refreshProjectsList() }
        }
    }
}
