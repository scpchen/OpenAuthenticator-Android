package com.openauthenticator.android.ui

import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.openauthenticator.android.model.TokenRecord

class TokenAdapter(
    private val onClick: (TokenRecord) -> Unit,
    private val onLongClick: (TokenRecord) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var all: List<TokenRecord> = emptyList()
    private var shown: List<TokenRecord> = emptyList()
    private var query: String = ""
    private var footerText: String = ""

    fun submit(tokens: List<TokenRecord>, query: String) {
        all = tokens
        this.query = query.trim()
        shown = if (this.query.isEmpty()) {
            tokens
        } else {
            val needle = this.query.lowercase()
            tokens.filter { token ->
                token.name.lowercase().contains(needle) ||
                    token.remark.lowercase().contains(needle) ||
                    token.displayName().lowercase().contains(needle)
            }
        }
        footerText = I18n.t("- 共{0}个 -").replace("{0}", tokens.size.toString())
        notifyDataSetChanged()
    }

    fun shownCount(): Int = shown.size

    fun totalCount(): Int = all.size

    fun clearAll() {
        all = emptyList()
        shown = emptyList()
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = if (shown.isEmpty()) 0 else shown.size + 1

    override fun getItemViewType(position: Int): Int = if (position >= shown.size) TYPE_FOOTER else TYPE_TOKEN

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_FOOTER) {
            val label = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(Theme.secondaryText())
                includeFontPadding = false
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(parent.context, 72f)).apply {
                    topMargin = Ui.dp(parent.context, 14f)
                }
            }
            FooterHolder(label)
        } else {
            TokenHolder(TokenCardView(parent.context))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is FooterHolder) {
            holder.label.text = footerText
            holder.label.setTextColor(Theme.secondaryText())
        } else if (holder is TokenHolder) {
            val record = shown[position]
            holder.card.bind(record)
            holder.card.onClick = { onClick(record) }
            holder.card.onLongClick = { onLongClick(record) }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && holder is TokenHolder && payloads.contains(PAYLOAD_TIME)) {
            holder.card.bindTime(System.currentTimeMillis())
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    private class TokenHolder(val card: TokenCardView) : RecyclerView.ViewHolder(card)

    private class FooterHolder(val label: TextView) : RecyclerView.ViewHolder(label)

    companion object {
        const val TYPE_TOKEN = 0
        const val TYPE_FOOTER = 1
        const val PAYLOAD_TIME = "time"
    }
}
