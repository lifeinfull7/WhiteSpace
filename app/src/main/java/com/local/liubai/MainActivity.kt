package com.local.liubai

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainActivity : AppCompatActivity() {

    private lateinit var storage: NoteStorage
    private lateinit var adapter: NoteAdapter
    private lateinit var tvSubtitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var etSearch: EditText

    private var allNotes: List<NoteItem> = emptyList()
    private var pendingRestoreOverwrite = false

    private val exportTxtLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                val txt = storage.buildExportTxt()
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(txt.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "已导出 TXT", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "导出失败：${e.message}", Toast.LENGTH_LONG).show()
            }
        }

    private val backupJsonLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                val json = storage.buildBackupJson()
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "本地备份已保存", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "备份失败：${e.message}", Toast.LENGTH_LONG).show()
            }
        }

    private val restoreJsonLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: ""
                val count = storage.restoreFromBackupJson(json, pendingRestoreOverwrite)
                refreshList()
                Toast.makeText(this, "已恢复 $count 条便签", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "恢复失败：备份文件格式有误", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        storage = NoteStorage(this)

        tvSubtitle = findViewById(R.id.tvSubtitle)
        tvEmpty = findViewById(R.id.tvEmpty)
        etSearch = findViewById(R.id.etSearch)
        val rvNotes = findViewById<RecyclerView>(R.id.rvNotes)
        val fabNewNote = findViewById<FloatingActionButton>(R.id.fabNewNote)
        val btnExportTxt = findViewById<TextView>(R.id.btnExportTxt)
        val btnBackup = findViewById<TextView>(R.id.btnBackup)
        val btnSettings = findViewById<TextView>(R.id.btnSettings)

        adapter = NoteAdapter(
            onClick = { note ->
                val intent = Intent(this, NoteEditorActivity::class.java)
                intent.putExtra(NoteEditorActivity.EXTRA_NOTE_ID, note.id)
                startActivity(intent)
            },
            onLongClick = { note ->
                AlertDialog.Builder(this)
                    .setTitle("删除便签")
                    .setMessage("确定删除这条便签吗？")
                    .setPositiveButton("删除") { _, _ ->
                        storage.deleteNote(note.id)
                        refreshList()
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        )

        rvNotes.layoutManager = LinearLayoutManager(this)
        rvNotes.adapter = adapter

        fabNewNote.setOnClickListener {
            startActivity(Intent(this, NoteEditorActivity::class.java))
        }

        btnExportTxt.setOnClickListener {
            if (storage.loadNotes().isEmpty()) {
                Toast.makeText(this, "暂无便签可导出", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val ts = TimeUtils.formatFileTimestamp(storage.getZoneId())
            exportTxtLauncher.launch("留白_$ts.txt")
        }

        btnBackup.setOnClickListener { showBackupMenu() }
        btnSettings.setOnClickListener { showSettingsMenu() }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        allNotes = storage.loadNotes()
        tvSubtitle.text = "共 ${allNotes.size} 条 · ${storage.getZoneName()}"
        applyFilter()
    }

    private fun applyFilter() {
        val q = etSearch.text?.toString()?.trim().orEmpty()
        val filtered = if (q.isEmpty()) {
            allNotes
        } else {
            allNotes.filter { it.content.contains(q, ignoreCase = true) }
        }
        adapter.submitList(filtered, storage.getZoneId())
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showBackupMenu() {
        val options = arrayOf(
            "本地备份（导出 .json）",
            "从本地恢复（合并到现有便签）",
            "从本地恢复（覆盖全部便签）"
        )
        AlertDialog.Builder(this)
            .setTitle("本地备份与恢复")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val ts = TimeUtils.formatFileTimestamp(storage.getZoneId())
                        backupJsonLauncher.launch("留白备份_$ts.json")
                    }
                    1 -> {
                        pendingRestoreOverwrite = false
                        restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                    2 -> {
                        pendingRestoreOverwrite = true
                        restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showSettingsMenu() {
        val options = arrayOf(
            "时区设置（当前：${storage.getZoneName()}）",
            "管理场景图标与标签"
        )
        AlertDialog.Builder(this)
            .setTitle("设置")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showTimezoneDialog()
                    1 -> showManageTagsDialog()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showTimezoneDialog() {
        val labels = TimeUtils.PRESETS.map { it.name }.toMutableList()
        labels.add("自定义时区（如 UTC+8 / Asia/Tokyo）")

        AlertDialog.Builder(this)
            .setTitle("选择时区")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < TimeUtils.PRESETS.size) {
                    val preset = TimeUtils.PRESETS[which]
                    storage.saveTimezone(preset.zoneId, preset.name)
                    refreshList()
                    Toast.makeText(this, "已设为 ${preset.name}", Toast.LENGTH_SHORT).show()
                } else {
                    showCustomTimezoneDialog()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showCustomTimezoneDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etZoneId = EditText(this).apply {
            hint = "时区 ID 或偏移（如 UTC+9、Asia/Tokyo、UTC-5）"
            setText(storage.getZoneId())
            maxLines = 1
        }
        val etZoneName = EditText(this).apply {
            hint = "显示名称（如 东京 UTC+9）"
            maxLines = 1
        }
        layout.addView(etZoneId)
        layout.addView(etZoneName)

        AlertDialog.Builder(this)
            .setTitle("自定义时区")
            .setView(layout)
            .setPositiveButton("保存") { _, _ ->
                val rawId = etZoneId.text.toString().trim()
                val rawName = etZoneName.text.toString().trim().ifEmpty { rawId }
                try {
                    java.time.ZoneId.of(rawId)
                    storage.saveTimezone(rawId, rawName)
                    refreshList()
                    Toast.makeText(this, "已设为 $rawName", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "无效时区，请填写如 UTC+8 或 Asia/Tokyo", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showManageTagsDialog() {
        val tags = storage.loadTags()
        val items = tags.map { "${it.emoji} [${it.label}]（点击删除）" }.toMutableList()
        items.add("＋ 添加新场景图标")
        items.add("↺ 恢复默认场景图标")

        AlertDialog.Builder(this)
            .setTitle("场景图标管理")
            .setItems(items.toTypedArray()) { _, which ->
                when {
                    which < tags.size -> {
                        val removed = tags.removeAt(which)
                        storage.saveTags(tags)
                        Toast.makeText(this, "已删除 [${removed.label}]", Toast.LENGTH_SHORT).show()
                        showManageTagsDialog()
                    }
                    which == tags.size -> showAddTagDialog()
                    else -> {
                        storage.saveTags(NoteStorage.DEFAULT_TAGS)
                        Toast.makeText(this, "已恢复默认图标", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("完成", null)
            .show()
    }

    private fun showAddTagDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etEmoji = EditText(this).apply {
            hint = "图标表情（可选，如 ☕）"
            maxLines = 1
        }
        val etLabel = EditText(this).apply {
            hint = "文字标签（如 咖啡馆，生成 [咖啡馆]）"
            maxLines = 1
        }
        layout.addView(etEmoji)
        layout.addView(etLabel)

        AlertDialog.Builder(this)
            .setTitle("添加场景图标")
            .setView(layout)
            .setPositiveButton("添加") { _, _ ->
                val emoji = etEmoji.text.toString().trim()
                val label = etLabel.text.toString().trim()
                if (label.isEmpty()) {
                    Toast.makeText(this, "请填写文字标签", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val tags = storage.loadTags()
                tags.add(SceneTag(emoji, label))
                storage.saveTags(tags)
                Toast.makeText(this, "已添加 [$label]", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
