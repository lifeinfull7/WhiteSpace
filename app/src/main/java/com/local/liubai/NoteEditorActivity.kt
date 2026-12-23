package com.local.liubai

import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.UUID

class NoteEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_NOTE_ID = "extra_note_id"
    }

    private lateinit var storage: NoteStorage
    private lateinit var etContent: EditText
    private lateinit var btnUndo: TextView
    private lateinit var btnRedo: TextView
    private lateinit var btnInsertTime: TextView
    private lateinit var tvCharCount: TextView
    private lateinit var sceneIconContainer: LinearLayout

    private val undoRedo = UndoRedoManager()
    private var isInternalChange = false

    private var noteId: String = ""
    private var createdAt: Long = 0L
    private var isExistingNote = false
    private var isDeleted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_note_editor)

        storage = NoteStorage(this)

        val btnBack = findViewById<TextView>(R.id.btnBack)
        val btnDelete = findViewById<TextView>(R.id.btnDelete)
        btnUndo = findViewById(R.id.btnUndo)
        btnRedo = findViewById(R.id.btnRedo)
        btnInsertTime = findViewById(R.id.btnInsertTime)
        tvCharCount = findViewById(R.id.tvCharCount)
        etContent = findViewById(R.id.etContent)
        sceneIconContainer = findViewById(R.id.sceneIconContainer)

        val passedId = intent.getStringExtra(EXTRA_NOTE_ID)
        val existing = if (passedId != null) storage.getNoteById(passedId) else null

        if (existing != null) {
            isExistingNote = true
            noteId = existing.id
            createdAt = existing.createdAt
            etContent.setText(existing.content)
            etContent.setSelection(existing.content.length)
        } else {
            isExistingNote = false
            noteId = UUID.randomUUID().toString()
            createdAt = System.currentTimeMillis()
            btnDelete.visibility = View.GONE
        }

        undoRedo.reset(etContent.text.toString(), etContent.selectionStart.coerceAtLeast(0))
        updateUndoRedoButtons()
        updateCharCount()
        refreshTimeButtonLabel()
        buildSceneIconBar()

        etContent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isInternalChange) return
                val text = s?.toString() ?: ""
                val cursor = etContent.selectionStart.coerceAtLeast(0)
                undoRedo.record(text, cursor)
                updateUndoRedoButtons()
                updateCharCount()
            }
        })

        btnBack.setOnClickListener { finish() }

        btnUndo.setOnClickListener {
            val snap = undoRedo.undo() ?: return@setOnClickListener
            applySnapshot(snap)
        }

        btnRedo.setOnClickListener {
            val snap = undoRedo.redo() ?: return@setOnClickListener
            applySnapshot(snap)
        }

        btnInsertTime.setOnClickListener {
            val formatted = TimeUtils.formatNow(storage.getZoneId())
            insertAtCursor("$formatted ")
            refreshTimeButtonLabel()
        }

        btnInsertTime.setOnLongClickListener {
            showQuickTimezoneDialog()
            true
        }

        btnDelete.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("删除便签")
                .setMessage("确定删除这条便签吗？")
                .setPositiveButton("删除") { _, _ ->
                    isDeleted = true
                    storage.deleteNote(noteId)
                    finish()
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    override fun onPause() {
        super.onPause()
        saveIfNeeded()
    }

    private fun saveIfNeeded() {
        if (isDeleted) return
        val content = etContent.text.toString()
        if (content.trim().isEmpty()) {
            if (isExistingNote) {
                storage.deleteNote(noteId)
            }
            return
        }
        val now = System.currentTimeMillis()
        storage.upsertNote(
            NoteItem(
                id = noteId,
                content = content,
                createdAt = createdAt,
                updatedAt = now
            )
        )
        isExistingNote = true
    }

    private fun applySnapshot(snap: UndoRedoManager.Snapshot) {
        isInternalChange = true
        etContent.setText(snap.text)
        etContent.setSelection(snap.cursor.coerceIn(0, snap.text.length))
        isInternalChange = false
        updateUndoRedoButtons()
        updateCharCount()
    }

    private fun insertAtCursor(snippet: String) {
        val editable = etContent.text ?: return
        val start = etContent.selectionStart.coerceAtLeast(0)
        val end = etContent.selectionEnd.coerceAtLeast(0)
        val min = minOf(start, end)
        val max = maxOf(start, end)

        isInternalChange = true
        editable.replace(min, max, snippet)
        val newCursor = (min + snippet.length).coerceIn(0, editable.length)
        etContent.setSelection(newCursor)
        isInternalChange = false

        undoRedo.record(editable.toString(), newCursor)
        updateUndoRedoButtons()
        updateCharCount()
    }

    private fun updateUndoRedoButtons() {
        btnUndo.isEnabled = undoRedo.canUndo()
        btnUndo.alpha = if (undoRedo.canUndo()) 1.0f else 0.3f
        btnRedo.isEnabled = undoRedo.canRedo()
        btnRedo.alpha = if (undoRedo.canRedo()) 1.0f else 0.3f
    }

    private fun updateCharCount() {
        val len = etContent.text?.length ?: 0
        tvCharCount.text = "$len 字"
    }

    private fun refreshTimeButtonLabel() {
        val zoneShort = storage.getZoneName().substringBefore(" ")
        val nowStr = TimeUtils.formatNow(storage.getZoneId())
        btnInsertTime.text = "🕒 $nowStr · $zoneShort"
    }

    private fun buildSceneIconBar() {
        sceneIconContainer.removeAllViews()
        val tags = storage.loadTags()
        val dp = resources.displayMetrics.density
        val columns = 6
        val itemHeight = (46 * dp).toInt()
        val margin = (3 * dp).toInt()

        val itemViews = mutableListOf<View>()

        for (tag in tags) {
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(this@NoteEditorActivity, R.drawable.bg_chip)
                setPadding((2 * dp).toInt(), (2 * dp).toInt(), (2 * dp).toInt(), (2 * dp).toInt())
                setOnClickListener {
                    insertAtCursor("[${tag.label}]\n")
                }
            }

            if (tag.emoji.isNotBlank()) {
                val tvEmoji = TextView(this).apply {
                    text = tag.emoji
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                }
                chip.addView(tvEmoji)
            }

            val tvLabel = TextView(this).apply {
                text = tag.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(this@NoteEditorActivity, R.color.ink_secondary))
                gravity = Gravity.CENTER
                val labelLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                if (tag.emoji.isNotBlank()) {
                    labelLp.topMargin = (2 * dp).toInt()
                }
                layoutParams = labelLp
            }
            chip.addView(tvLabel)

            itemViews.add(chip)
        }

        val addBtn = TextView(this).apply {
            text = "＋"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(this@NoteEditorActivity, R.color.ink_secondary))
            gravity = Gravity.CENTER
            background = ContextCompat.getDrawable(this@NoteEditorActivity, R.drawable.bg_chip)
            setOnClickListener { showAddTagDialog() }
        }
        itemViews.add(addBtn)

        val rows = itemViews.chunked(columns)
        for (rowItems in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                weightSum = columns.toFloat()
            }

            for (view in rowItems) {
                val cellLp = LinearLayout.LayoutParams(0, itemHeight, 1f).apply {
                    setMargins(margin, margin, margin, margin)
                }
                view.layoutParams = cellLp
                rowLayout.addView(view)
            }

            for (i in rowItems.size until columns) {
                val spacer = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, itemHeight, 1f).apply {
                        setMargins(margin, margin, margin, margin)
                    }
                }
                rowLayout.addView(spacer)
            }

            sceneIconContainer.addView(rowLayout)
        }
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
                buildSceneIconBar()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showQuickTimezoneDialog() {
        val items = TimeUtils.PRESETS.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("切换东八区参考地")
            .setItems(items) { _, which ->
                val preset = TimeUtils.PRESETS[which]
                storage.saveTimezone(preset.zoneId, preset.name)
                refreshTimeButtonLabel()
                Toast.makeText(this, "已切换：${preset.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
