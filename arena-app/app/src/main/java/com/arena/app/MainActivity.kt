package com.arena.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.view.View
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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import com.arena.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentUrl: String = ""
    private var pageLoadFailed = false

    companion object {
        private const val HAPP_PACKAGE = "com.happproxy"
        private const val URL_HOME = "https://arena.ai/"
        private const val URL_BATTLE = "https://arena.ai/?mode=battle"
        private const val URL_LEADERBOARD = "https://arena.ai/leaderboard"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWebView()
        setupActions()
        setupBackNavigation()

        if (!isNetworkAvailable()) {
            showError(getString(R.string.offline_message))
        } else {
            loadUrl(URL_HOME)
        }
    }

    private fun setupWebView() {
        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.arena_primary),
            ContextCompat.getColor(this, R.color.arena_accent)
        )
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(
            ContextCompat.getColor(this, R.color.arena_surface)
        )
        binding.swipeRefresh.setOnRefreshListener { reloadCurrentPage() }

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
            ContextCompat.getColor(this, R.color.arena_bg)
        )

        binding.webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                binding.progressBar.progress = newProgress
                binding.progressBar.visibility =
                    if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                // Keep native app title — don't show browser page titles
            }
        }

        binding.webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                pageLoadFailed = false
                binding.loadingOverlay.visibility = View.VISIBLE
                binding.errorOverlay.visibility = View.GONE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                binding.swipeRefresh.isRefreshing = false
                binding.loadingOverlay.visibility = View.GONE
                if (!pageLoadFailed) {
                    binding.errorOverlay.visibility = View.GONE
                }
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
                    if (url.contains("arena.ai") || url.contains("lmarena.ai")) {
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
        binding.btnRefresh.setOnClickListener { reloadCurrentPage() }
        binding.btnShare.setOnClickListener { shareArena() }
        binding.btnRetry.setOnClickListener {
            if (!isNetworkAvailable()) {
                Toast.makeText(this, getString(R.string.offline_message), Toast.LENGTH_SHORT).show()
            }
            reloadCurrentPage()
        }
        binding.btnOpenHapp.setOnClickListener { openHappApp() }

        binding.tabHome.setOnClickListener { navigateTab(URL_HOME, binding.tabHome) }
        binding.tabBattle.setOnClickListener { navigateTab(URL_BATTLE, binding.tabBattle) }
        binding.tabLeaderboard.setOnClickListener {
            navigateTab(URL_LEADERBOARD, binding.tabLeaderboard)
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.webView.canGoBack()) {
                    binding.webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun navigateTab(url: String, selectedTab: MaterialButton) {
        selectTab(selectedTab)
        loadUrl(url)
    }

    private fun selectTab(selectedTab: MaterialButton) {
        val tabs = listOf(binding.tabHome, binding.tabBattle, binding.tabLeaderboard)
        val primary = ContextCompat.getColor(this, R.color.arena_primary)
        val secondary = ContextCompat.getColor(this, R.color.arena_text_secondary)

        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            tab.setTextColor(if (isSelected) primary else secondary)
            tab.iconTint = ContextCompat.getColorStateList(
                this,
                if (isSelected) R.color.arena_primary else R.color.arena_text_secondary
            )
        }
    }

    private fun loadUrl(url: String) {
        currentUrl = url
        pageLoadFailed = false
        binding.errorOverlay.visibility = View.GONE
        binding.webView.loadUrl(url)
    }

    private fun reloadCurrentPage() {
        if (currentUrl.isEmpty()) {
            loadUrl(URL_HOME)
        } else {
            binding.webView.reload()
        }
    }

    private fun showError(message: String? = null) {
        binding.loadingOverlay.visibility = View.GONE
        binding.swipeRefresh.isRefreshing = false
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

    private fun shareArena() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text))
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.action_share)))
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
}
