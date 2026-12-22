package com.openauthenticator.android.ui

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.openauthenticator.android.App
import com.openauthenticator.android.R
import com.openauthenticator.android.data.ImportExport
import com.openauthenticator.android.data.SettingsStore
import com.openauthenticator.android.model.TokenRecord

class MainActivity : AppCompatActivity() {

    private val app: App get() = application as App

    private var tokens: MutableList<TokenRecord> = mutableListOf()
    private var query: String = ""
    private var currentTab: Int = 0

    private lateinit var root: FrameLayout
    private lateinit var tokenTab: FrameLayout
    private lateinit var meTab: ScrollView
    private lateinit var recycler: RecyclerView
    private lateinit var adapter: TokenAdapter
    private lateinit var emptyView: LinearLayout
    private lateinit var emptyTitle: TextView
    private lateinit var emptySubtitle: TextView
    private lateinit var navToken: LinearLayout
    private lateinit var navMe: LinearLayout
    private lateinit var lockOverlay: FrameLayout
    private var searchEdit: EditText? = null

    private val handler = Handler(Looper.getMainLooper())
    private var lastTickSecond: Long = -1L
    private var lockRequestInFlight: Boolean = false

    private val ticker = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val second = now / 1000
            if (second != lastTickSecond) {
                lastTickSecond = second
                val count = adapter.itemCount
                if (count > 0) {
                    adapter.notifyItemRangeChanged(0, count, TokenAdapter.PAYLOAD_TIME)
                }
            }
            handler.postDelayed(this, 200)
        }
    }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris != null && uris.isNotEmpty()) {
                importFromUris(uris)
            }
        }

    private val credentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            lockRequestInFlight = false
            if (result.resultCode == RESULT_OK) {
                app.unlocked = true
                lockOverlay.visibility = View.GONE
            } else {
                finishAffinity()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.setLanguage(app.settings.language, this)
        Theme.apply(this)
        Theme.applySystemBars(this)
        adapter = TokenAdapter(
            onClick = { token -> copyTokenCode(token) },
            onLongClick = { token -> showTokenActions(token) }
        )
        buildUi()
        loadTokens()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        app.onAppForegrounded()
        if (!ensureUnlocked()) {
            return
        }
    }

    override fun onResume() {
        super.onResume()
        if (!ensureUnlocked()) {
            return
        }
        val settings = app.settings
        I18n.setLanguage(settings.language, this)
        if (Theme.themeColorName != settings.themeColor ||
            Theme.showNextToken != settings.showNextToken ||
            Theme.english != I18n.isEnglish()
        ) {
            recreate()
            return
        }
        loadTokens()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onStop() {
        super.onStop()
        app.onAppBackgrounded()
    }

    private fun ensureUnlocked(): Boolean {
        if (!app.settings.appLock) {
            app.unlocked = true
            lockOverlay.visibility = View.GONE
            return true
        }
        if (app.unlocked) {
            lockOverlay.visibility = View.GONE
            return true
        }
        lockOverlay.visibility = View.VISIBLE
        if (!lockRequestInFlight) {
            requestCredential()
        }
        return false
    }

    private fun requestCredential() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            app.unlocked = true
            lockOverlay.visibility = View.GONE
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent(
            I18n.t("验证身份"), I18n.t("请验证身份以继续")
        )
        if (intent == null) {
            app.unlocked = true
            lockOverlay.visibility = View.GONE
            return
        }
        lockRequestInFlight = true
        credentialLauncher.launch(intent)
    }

    private fun loadTokens() {
        tokens = app.tokenStore.load()
        refreshTokens()
    }

    private fun saveTokens() {
        app.tokenStore.save(tokens)
    }

    private fun refreshTokens() {
        adapter.submit(tokens, query)
        val shown = adapter.shownCount()
        recycler.visibility = if (shown > 0) View.VISIBLE else View.GONE
        emptyView.visibility = if (shown > 0) View.GONE else View.VISIBLE
        val hasAny = adapter.totalCount() > 0
        emptyTitle.text = if (hasAny) I18n.t("没有找到相关令牌") else I18n.t("暂无令牌")
        emptySubtitle.text = if (hasAny) "" else I18n.t("点击右下角 + 添加令牌")
        emptySubtitle.visibility = if (hasAny) View.GONE else View.VISIBLE
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val value = data.toString()
        val lower = value.lowercase()
        if (!lower.startsWith("otpauth://") && !lower.startsWith("otpauth-migration://")) return
        val records = ImportExport.createTokensFromScannedValue(value)
        if (records.isEmpty()) {
            Ui.toast(this, I18n.t("无效的令牌内容"))
            return
        }
        val merged = ImportExport.mergeImportedTokens(records, tokens)
        tokens = merged.tokens
        saveTokens()
        refreshTokens()
        Ui.toast(this, importSummary(merged.added, merged.updated, 0))
    }

    private fun importFromUris(uris: List<Uri>) {
        val allRecords = ArrayList<TokenRecord>()
        var rejected = 0
        for (uri in uris) {
            val content = readTextFromUri(uri)
            if (content == null || content.isBlank()) {
                rejected++
                continue
            }
            val result = ImportExport.parseImportedTokenContent(content)
            allRecords.addAll(result.records)
            rejected += result.rejected
        }
        if (allRecords.isEmpty()) {
            if (rejected > 0) {
                Ui.toast(this, importSummary(0, 0, rejected))
            } else {
                Ui.toast(this, I18n.t("无法识别的内容"))
            }
            return
        }
        val merged = ImportExport.mergeImportedTokens(allRecords, tokens)
        tokens = merged.tokens
        saveTokens()
        refreshTokens()
        Ui.toast(this, importSummary(merged.added, merged.updated, rejected))
    }

    private fun readTextFromUri(uri: Uri): String? {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                val limited = if (bytes.size > MAX_IMPORT_BYTES) bytes.copyOf(MAX_IMPORT_BYTES) else bytes
                String(limited, Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun importSummary(added: Int, updated: Int, rejected: Int): String {
        val parts = ArrayList<String>()
        if (added > 0) parts.add(I18n.t("导入成功：{0} 个").replace("{0}", added.toString()))
        if (updated > 0) parts.add(I18n.t("已更新 {0} 个令牌").replace("{0}", updated.toString()))
        if (rejected > 0) parts.add(I18n.t("已跳过 {0} 个无效令牌").replace("{0}", rejected.toString()))
        if (parts.isEmpty()) return I18n.t("无法识别的内容")
        return parts.joinToString(I18n.t("，"))
    }

    private fun copyTokenCode(token: TokenRecord) {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(token.displayName(Theme.english), token.formattedCode()))
        Ui.toast(this, I18n.t("令牌已复制"))
    }

    private fun showTokenActions(token: TokenRecord) {
        val items = ArrayList<Ui.SheetItem>()
        if (token.isHotp()) {
            items.add(Ui.SheetItem(R.drawable.ic_refresh, I18n.t("下一组")) {
                token.counter += 1
                token.modifiedTime = System.currentTimeMillis()
                saveTokens()
                refreshTokens()
            })
        }
        items.add(Ui.SheetItem(R.drawable.ic_edit, I18n.t("编辑")) {
            val intent = Intent(this, AddTokenActivity::class.java)
            intent.putExtra(AddTokenActivity.EXTRA_TOKEN_ID, token.id)
            startActivity(intent)
        })
        if (tokens.indexOfFirst { it.id == token.id } > 0) {
            items.add(Ui.SheetItem(R.drawable.ic_star, I18n.t("置顶")) {
                val index = tokens.indexOfFirst { it.id == token.id }
                if (index > 0) {
                    val moved = tokens.removeAt(index)
                    tokens.add(0, moved)
                    saveTokens()
                    refreshTokens()
                }
            })
        }
        items.add(Ui.SheetItem(R.drawable.ic_delete, I18n.t("删除"), danger = true) {
            Ui.showConfirmDialog(
                activity = this,
                title = I18n.t("删除令牌"),
                message = I18n.t("确定要删除“{0}”吗？删除后无法恢复。").replace("{0}", token.displayName(Theme.english)),
                confirmText = I18n.t("删除"),
                danger = true
            ) {
                tokens.removeAll { it.id == token.id }
                saveTokens()
                refreshTokens()
                Ui.toast(this, I18n.t("已删除"))
            }
        })
        Ui.showSheet(this, token.displayName(Theme.english), items)
    }

    private fun showAddSheet() {
        val items = listOf(
            Ui.SheetItem(R.drawable.ic_edit, I18n.t("录入")) {
                startActivity(Intent(this, AddTokenActivity::class.java))
            },
            Ui.SheetItem(R.drawable.ic_scan, I18n.t("扫码")) {
                startActivity(Intent(this, ScanActivity::class.java))
            },
            Ui.SheetItem(R.drawable.ic_download, I18n.t("导入"), subtitle = I18n.t("支持 JSON、TXT、CSV、otpauth 与 2FA 备份")) {
                importLauncher.launch(arrayOf("*/*"))
            }
        )
        Ui.showSheet(this, I18n.t("新增令牌"), items)
    }

    private fun buildUi() {
        root = FrameLayout(this).apply { setBackgroundColor(Theme.pageBg()) }
        val host = FrameLayout(this)
        root.addView(host, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        tokenTab = buildTokenTab()
        host.addView(tokenTab, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        meTab = buildMeTab()
        host.addView(meTab, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val pill = buildNavPill()
        root.addView(
            pill,
            FrameLayout.LayoutParams(Ui.dp(this, 200f), Ui.dp(this, 56f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = Ui.dp(this@MainActivity, 14f)
            }
        )

        lockOverlay = buildLockOverlay()
        root.addView(lockOverlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        setContentView(root)
        switchTab(0)
    }

    private fun buildTokenTab(): FrameLayout {
        val context = this
        val frame = FrameLayout(context)

        val title = Ui.text(context, I18n.t("令牌"), 28f, Theme.primaryText(), bold = true)
        frame.addView(title, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START, intArrayOf(Ui.dp(context, 20f), Ui.dp(context, 14f), 0, 0)))

        val searchBar = FrameLayout(context).apply {
            background = Ui.rounded(context, Theme.searchBg(), 20f, Theme.searchBorder(), 1f)
        }
        val searchIcon = Ui.icon(context, R.drawable.ic_search, 15f, Theme.secondaryText())
        searchBar.addView(searchIcon, Ui.lp(Ui.dp(context, 15f), Ui.dp(context, 15f), Gravity.START or Gravity.CENTER_VERTICAL, intArrayOf(Ui.dp(context, 13f), 0, 0, 0)))
        val edit = Ui.editText(context, I18n.t("搜索令牌"), InputType.TYPE_CLASS_TEXT)
        edit.setPadding(Ui.dp(context, 34f), 0, Ui.dp(context, 14f), 0)
        edit.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString() ?: ""
                refreshTokens()
            }
        })
        searchBar.addView(edit)
        searchEdit = edit
        frame.addView(searchBar, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 40f), Gravity.TOP, intArrayOf(Ui.dp(context, 20f), Ui.dp(context, 72f), Ui.dp(context, 20f), 0)))

        recycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@MainActivity.adapter
            clipToPadding = false
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 122f), Ui.dp(context, 20f), Ui.dp(context, 124f))
            overScrollMode = View.OVER_SCROLL_NEVER
            itemAnimator = null
        }
        frame.addView(recycler, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        emptyView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(context, 190f), 0, 0)
        }
        val emptyIconWrap = FrameLayout(context).apply {
            background = Ui.circle(context, Theme.accentTint())
        }
        emptyIconWrap.addView(Ui.icon(context, R.drawable.ic_key, 34f, Theme.accent), FrameLayout.LayoutParams(Ui.dp(context, 34f), Ui.dp(context, 34f), Gravity.CENTER))
        emptyView.addView(emptyIconWrap, LinearLayout.LayoutParams(Ui.dp(context, 72f), Ui.dp(context, 72f)))
        emptyTitle = Ui.text(context, "", 16f, Theme.primaryText(), medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(context, 16f) }
        }
        emptyView.addView(emptyTitle)
        emptySubtitle = Ui.text(context, "", 13f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(context, 6f) }
        }
        emptyView.addView(emptySubtitle)
        frame.addView(emptyView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        val fab = FrameLayout(context).apply {
            background = Ui.circle(context, Theme.accent)
            elevation = Ui.dp(context, 8f).toFloat()
            setOnClickListener { showAddSheet() }
        }
        val plus = Ui.icon(context, R.drawable.ic_plus, 24f, Theme.accentContrast())
        fab.addView(plus, FrameLayout.LayoutParams(Ui.dp(context, 24f), Ui.dp(context, 24f), Gravity.CENTER))
        frame.addView(fab, Ui.lp(Ui.dp(context, 50f), Ui.dp(context, 50f), Gravity.BOTTOM or Gravity.END, intArrayOf(0, 0, Ui.dp(context, 20f), Ui.dp(context, 84f))))

        return frame
    }

    private fun buildMeTab(): ScrollView {
        val context = this
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 14f), Ui.dp(context, 20f), Ui.dp(context, 120f))
        }
        val title = Ui.text(context, I18n.t("我的"), 28f, Theme.primaryText(), bold = true)
        column.addView(title)

        val accountCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(context, Theme.cardBg(), 15f)
            setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 75f)).apply {
                topMargin = Ui.dp(context, 16f)
            }
        }
        val avatar = FrameLayout(context).apply { background = Ui.circle(context, Theme.accentTint()) }
        avatar.addView(Ui.icon(context, R.drawable.ic_key, 24f, Theme.accent), FrameLayout.LayoutParams(Ui.dp(context, 24f), Ui.dp(context, 24f), Gravity.CENTER))
        accountCard.addView(avatar, LinearLayout.LayoutParams(Ui.dp(context, 48f), Ui.dp(context, 48f)))
        val accountTexts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(context, 14f) }
        }
        accountTexts.addView(Ui.text(context, I18n.t("开源验证器"), 18f, Theme.primaryText(), bold = true))
        accountTexts.addView(Ui.text(context, I18n.t("密钥仅保存在本机"), 15f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(context, 4f) }
        })
        accountCard.addView(accountTexts)
        column.addView(accountCard)

        val backupCard = buildRowCard(
            listOf(
                MeRow(R.drawable.ic_download, I18n.t("备份导出")) {
                    startActivity(Intent(this, BackupActivity::class.java))
                }
            )
        )
        column.addView(backupCard)

        val settingsCard = buildRowCard(
            listOf(
                MeRow(R.drawable.ic_palette, I18n.t("外观与主题")) {
                    startActivity(Intent(this, SettingsActivity::class.java))
                },
                MeRow(R.drawable.ic_shield, I18n.t("功能与安全")) {
                    startActivity(Intent(this, SettingsActivity::class.java))
                }
            )
        )
        column.addView(settingsCard)

        val aboutCard = buildRowCard(
            listOf(
                MeRow(R.drawable.ic_link, I18n.t("开源地址")) {
                    openExternalUrl(URL_SOURCE)
                },
                MeRow(R.drawable.ic_doc, I18n.t("用户协议")) {
                    openExternalUrl(URL_AGREEMENT)
                },
                MeRow(R.drawable.ic_shield, I18n.t("隐私声明")) {
                    openExternalUrl(URL_AGREEMENT)
                },
                MeRow(R.drawable.ic_info, I18n.t("关于")) {
                    showAboutDialog()
                }
            )
        )
        column.addView(aboutCard)

        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return scroll
    }

    private data class MeRow(val iconRes: Int, val label: String, val onClick: () -> Unit)

    private fun buildRowCard(rows: List<MeRow>): LinearLayout {
        val context = this
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(context, Theme.cardBg(), 15f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 10f)
            }
        }
        rows.forEachIndexed { index, row ->
            val rowView = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 18f), 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 60f))
                background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
                setOnClickListener { row.onClick() }
            }
            val iconView = Ui.icon(context, row.iconRes, 20f, Theme.secondaryText())
            iconView.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 20f), Ui.dp(context, 20f)).apply { marginEnd = Ui.dp(context, 16f) }
            rowView.addView(iconView)
            rowView.addView(Ui.text(context, row.label, 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val chevron = Ui.icon(context, R.drawable.ic_chevron_right, 18f, Theme.secondaryText())
            chevron.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 18f), Ui.dp(context, 18f))
            rowView.addView(chevron)
            card.addView(rowView)
            if (index != rows.lastIndex) {
                card.addView(Ui.divider(context, 56f, 0f))
            }
        }
        return card
    }

    private fun buildNavPill(): LinearLayout {
        val context = this
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(context, Theme.cardBg(), 28f)
            elevation = Ui.dp(context, 6f).toFloat()
            setPadding(Ui.dp(context, 10f), 0, Ui.dp(context, 10f), 0)
        }
        navToken = makeNavItem(R.drawable.ic_key, I18n.t("令牌")) { switchTab(0) }
        navMe = makeNavItem(R.drawable.ic_person, I18n.t("我的")) { switchTab(1) }
        pill.addView(navToken)
        pill.addView(navMe)
        return pill
    }

    private fun makeNavItem(iconRes: Int, label: String, onClick: () -> Unit): LinearLayout {
        val context = this
        val item = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }
        val iconView = Ui.icon(context, iconRes, 22f, Theme.primaryText())
        iconView.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 22f), Ui.dp(context, 22f))
        item.addView(iconView)
        val labelView = Ui.text(context, label, 10f, Theme.primaryText(), medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 3f)
            }
        }
        item.addView(labelView)
        return item
    }

    private fun applyNavSelection() {
        val selectedToken = currentTab == 0
        styleNavItem(navToken, selectedToken)
        styleNavItem(navMe, !selectedToken)
    }

    private fun styleNavItem(item: LinearLayout, selected: Boolean) {
        val color = if (selected) Theme.accent else Theme.primaryText()
        for (i in 0 until item.childCount) {
            val child = item.getChildAt(i)
            if (child is android.widget.ImageView) {
                child.setColorFilter(color)
            } else if (child is TextView) {
                child.setTextColor(color)
            }
        }
    }

    private fun switchTab(index: Int) {
        currentTab = index
        tokenTab.visibility = if (index == 0) View.VISIBLE else View.GONE
        meTab.visibility = if (index == 1) View.VISIBLE else View.GONE
        applyNavSelection()
    }

    private fun buildLockOverlay(): FrameLayout {
        val context = this
        val overlay = FrameLayout(context).apply {
            setBackgroundColor(Theme.pageBg())
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setOnClickListener { requestCredential() }
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        val iconWrap = FrameLayout(context).apply { background = Ui.circle(context, Theme.accentTint()) }
        iconWrap.addView(Ui.icon(context, R.drawable.ic_lock, 30f, Theme.accent), FrameLayout.LayoutParams(Ui.dp(context, 30f), Ui.dp(context, 30f), Gravity.CENTER))
        column.addView(iconWrap, LinearLayout.LayoutParams(Ui.dp(context, 68f), Ui.dp(context, 68f)))
        val title = Ui.text(context, I18n.t("应用已锁定"), 17f, Theme.primaryText(), bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(context, 16f) }
        }
        column.addView(title)
        val subtitle = Ui.text(context, I18n.t("请验证身份以继续"), 13f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(context, 6f) }
        }
        column.addView(subtitle)
        overlay.addView(column)
        return overlay
    }

    private fun showAboutDialog() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: VERSION_FALLBACK
        } catch (_: Throwable) {
            VERSION_FALLBACK
        }
        val message = I18n.t("版本") + "：" + version + "\n" +
            I18n.t("基于鸿蒙版 OpenAuthenticator 1.4.5 移植的开源双因素验证器，支持 TOTP、HOTP 与 Steam 令牌。") + "\n\n" +
            I18n.t("所有令牌均加密保存在本机") + "\n" + URL_SOURCE
        Ui.showMessageDialog(this, I18n.t("关于"), message)
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
            Ui.toast(this, I18n.t("没有找到可打开的应用"))
        }
    }

    companion object {
        private const val MAX_IMPORT_BYTES = 8 * 1024 * 1024
        private const val VERSION_FALLBACK = "1.4.5-android.1"
        const val URL_SOURCE = "https://gitcode.com/mroble/Authenticator"
        const val URL_AGREEMENT = "https://gitcode.com/mroble/Tool_2FA/raw/main/cloud-hosting/public/user-agreement.html"
    }
}
