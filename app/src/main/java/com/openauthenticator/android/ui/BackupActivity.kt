package com.openauthenticator.android.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.openauthenticator.android.App
import com.openauthenticator.android.R
import com.openauthenticator.android.data.ImportExport
import com.openauthenticator.android.model.TokenRecord

class BackupActivity : AppCompatActivity() {
    private val app: App get() = application as App

    private val createJsonLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeJsonBackup(uri)
        }

    private val treeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) exportQrImages(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris != null && uris.isNotEmpty()) importFromUris(uris)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.setLanguage(app.settings.language, this)
        Theme.apply(this)
        Theme.applySystemBars(this)

        val context = this
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.pageBg())
        }
        root.addView(Ui.headerRow(this, I18n.t("备份导出")))

        val scroll = ScrollView(context).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), Ui.dp(context, 30f))
        }

        column.addView(sectionTitle(I18n.t("导出备份")))
        val exportCard = card()
        exportCard.addView(actionRow(R.drawable.ic_download, I18n.t("导出 JSON"), I18n.t("生成与鸿蒙版兼容的备份文件，可导入回鸿蒙版或本应用")) {
            createJsonLauncher.launch(ImportExport.exportFileName())
        })
        exportCard.addView(Ui.divider(context, 56f, 0f))
        exportCard.addView(actionRow(R.drawable.ic_qr, I18n.t("导出二维码"), I18n.t("选择保存文件夹后，为每个令牌生成一张 otpauth 二维码图片")) {
            treeLauncher.launch(null)
        })
        column.addView(exportCard)

        column.addView(sectionTitle(I18n.t("导入备份")))
        val importCard = card()
        importCard.addView(actionRow(R.drawable.ic_download, I18n.t("从文件导入"), I18n.t("支持 JSON、TXT、CSV、otpauth 与 2FA 备份")) {
            importLauncher.launch(arrayOf("*/*"))
        })
        column.addView(importCard)

        val tip = Ui.text(context, I18n.t("所有令牌均加密保存在本机"), 12f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 18f)
                leftMargin = Ui.dp(context, 4f)
            }
        }
        column.addView(tip)

        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll)
        setContentView(root)
    }

    private fun sectionTitle(title: String): TextView {
        return Ui.text(this, title, 13f, Theme.secondaryText(), medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(this@BackupActivity, 22f)
                bottomMargin = Ui.dp(this@BackupActivity, 10f)
                marginStart = Ui.dp(this@BackupActivity, 4f)
            }
        }
    }

    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@BackupActivity, Theme.cardBg(), 15f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun actionRow(iconRes: Int, label: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 18f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 68f))
            background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
            setOnClickListener { onClick() }
        }
        val iconView = Ui.icon(context, iconRes, 20f, Theme.secondaryText())
        iconView.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 20f), Ui.dp(context, 20f)).apply { marginEnd = Ui.dp(context, 16f) }
        row.addView(iconView)
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(Ui.text(context, label, 15f, Theme.primaryText(), medium = true))
        texts.addView(Ui.text(context, subtitle, 12f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 3f)
            }
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        row.addView(texts)
        val chevron = Ui.icon(context, R.drawable.ic_chevron_right, 18f, Theme.secondaryText())
        chevron.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 18f), Ui.dp(context, 18f))
        row.addView(chevron)
        return row
    }

    private fun writeJsonBackup(uri: Uri) {
        val tokens = app.tokenStore.load()
        if (tokens.isEmpty()) {
            Ui.toast(this, I18n.t("暂无令牌"))
            return
        }
        try {
            val json = ImportExport.buildExportJson(tokens)
            contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("no stream")
            Ui.toast(this, I18n.t("导出成功"))
        } catch (_: Throwable) {
            Ui.toast(this, I18n.t("导出失败"))
        }
    }

    private fun exportQrImages(treeUri: Uri) {
        val tokens = app.tokenStore.load()
        if (tokens.isEmpty()) {
            Ui.toast(this, I18n.t("暂无令牌"))
            return
        }
        var exported = 0
        try {
            val parentId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
            val stamp = ImportExport.exportStamp()
            tokens.forEachIndexed { index, token ->
                val bitmap = encodeQr(ImportExport.buildOtpAuthUri(token))
                val documentUri = DocumentsContract.createDocument(
                    contentResolver, parentUri, "image/png", "OpenAuthenticator_${stamp}_${index + 1}.png"
                )
                if (documentUri != null) {
                    contentResolver.openOutputStream(documentUri)?.use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }
                    exported++
                }
                bitmap.recycle()
            }
            if (exported > 0) {
                Ui.toast(this, I18n.t("已导出 {0} 张二维码").replace("{0}", exported.toString()))
            } else {
                Ui.toast(this, I18n.t("导出失败"))
            }
        } catch (_: Throwable) {
            Ui.toast(this, I18n.t("导出失败"))
        }
    }

    private fun encodeQr(text: String, size: Int = 720): Bitmap {
        val hints = HashMap<EncodeHintType, Any>()
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.MARGIN] = 2
        hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    private fun importFromUris(uris: List<Uri>) {
        val allRecords = ArrayList<TokenRecord>()
        var rejected = 0
        for (uri in uris) {
            val content = try {
                contentResolver.openInputStream(uri)?.use { stream ->
                    String(stream.readBytes().let { if (it.size > MAX_IMPORT_BYTES) it.copyOf(MAX_IMPORT_BYTES) else it }, Charsets.UTF_8)
                }
            } catch (_: Throwable) {
                null
            }
            if (content.isNullOrBlank()) {
                rejected++
                continue
            }
            val result = ImportExport.parseImportedTokenContent(content)
            allRecords.addAll(result.records)
            rejected += result.rejected
        }
        if (allRecords.isEmpty()) {
            if (rejected > 0) {
                Ui.toast(this, I18n.t("已跳过 {0} 个无效令牌").replace("{0}", rejected.toString()))
            } else {
                Ui.toast(this, I18n.t("无法识别的内容"))
            }
            return
        }
        val current = app.tokenStore.load()
        val merged = ImportExport.mergeImportedTokens(allRecords, current)
        if (!app.tokenStore.save(merged.tokens)) {
            Ui.toast(this, I18n.t("保存失败，请重试")).toString()
            return
        }
        val parts = ArrayList<String>()
        if (merged.added > 0) parts.add(I18n.t("导入成功：{0} 个").replace("{0}", merged.added.toString()))
        if (merged.updated > 0) parts.add(I18n.t("已更新 {0} 个令牌").replace("{0}", merged.updated.toString()))
        if (rejected > 0) parts.add(I18n.t("已跳过 {0} 个无效令牌").replace("{0}", rejected.toString()))
        Ui.toast(this, parts.joinToString(I18n.t("，")))
        setResult(Activity.RESULT_OK)
    }

    companion object {
        private const val MAX_IMPORT_BYTES = 8 * 1024 * 1024
    }
}
