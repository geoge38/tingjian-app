package com.tingjian.app.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast

object WeChatHelper {
    private const val WECHAT_PACKAGE = "com.tencent.mm"

    fun isWeChatInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(WECHAT_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun copyToClipboard(context: Context, text: String, showToast: Boolean = true) {
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("听见文字", text))
        if (showToast) {
            Toast.makeText(context, "已复制文字，可以直接粘贴", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Copies text to clipboard as a backup and launches WeChat share chooser directly.
     */
    fun sendTextToWeChat(context: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            Toast.makeText(context, "还没有文字，请先说话或点常用语", Toast.LENGTH_SHORT).show()
            return
        }
        copyToClipboard(context, clean, showToast = false)

        if (isWeChatInstalled(context)) {
            try {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, clean)
                    setPackage(WECHAT_PACKAGE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(shareIntent)
                Toast.makeText(context, "请选择要发给的微信好友（文字也已复制）", Toast.LENGTH_LONG).show()
                return
            } catch (_: Exception) {
                // Fall through to copy + open WeChat
            }
            copyAndOpenWeChat(context, clean)
        } else {
            val chooser = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, clean)
                },
                "发送文字"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Toast.makeText(context, "文字已复制，请选择发送方式", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Copies text and jumps straight into WeChat so Mom can paste into an already-open chat.
     */
    fun copyAndOpenWeChat(context: Context, text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            copyToClipboard(context, clean, showToast = false)
        }
        val launched = openWeChat(context)
        if (launched) {
            Toast.makeText(
                context,
                if (clean.isNotEmpty()) "文字已复制！点微信输入框粘贴即可发送" else "正在打开微信",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(context, "手机未安装微信，文字已复制到剪贴板", Toast.LENGTH_LONG).show()
        }
    }

    fun openWeChat(context: Context): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(WECHAT_PACKAGE)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
