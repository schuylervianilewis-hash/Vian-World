package com.example.feature.utilities

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.documentfile.provider.DocumentFile
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * Full activity surface for splitting large text files. System status and navigation bars remain
 * visible; file input/output use Android's Storage Access Framework and streaming IO.
 */
class TextFileSplitterActivity : ComponentActivity() {
    private var sourceUri: Uri? = null
    private var sourceName: String = ""
    private var destinationTreeUri: Uri? = null
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var selectedFileView: TextView
    private lateinit var destinationView: TextView
    private lateinit var splitLinesInput: EditText
    private lateinit var markdownCheck: CheckBox
    private lateinit var previewView: TextView
    private lateinit var statusView: TextView
    private lateinit var splitButton: Button
    private lateinit var previewButton: Button
    private var ioTaskRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sourceUri = savedInstanceState?.getString(STATE_SOURCE_URI)?.let(Uri::parse)
        sourceName = savedInstanceState?.getString(STATE_SOURCE_NAME).orEmpty()
        destinationTreeUri = savedInstanceState?.getString(STATE_DESTINATION_URI)?.let(Uri::parse)
        buildScreen()
        refreshSelections()
    }

    private fun buildScreen() {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 18, 18))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(56)
            )
            setBackgroundColor(Color.rgb(29, 185, 84))
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT)
            setOnClickListener { finish() }
            contentDescription = "Back"
        }
        val title = TextView(this).apply {
            text = "Text File Splitter"
            textSize = 19f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        toolbar.addView(back)
        toolbar.addView(title)
        root.addView(toolbar)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(24))
        }
        fun addText(text: String, size: Float = 14f, color: Int = Color.LTGRAY, bold: Boolean = false): TextView {
            val view = TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
                if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, dp(6), 0, dp(6))
            }
            content.addView(view)
            return view
        }
        fun addButton(label: String, action: () -> Unit): Button {
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { action() }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(48)
                ).apply { topMargin = dp(8) }
            }
            content.addView(button)
            return button
        }

        addText("Split a large text or log file into smaller parts. The original file is never changed.")
        addButton("Open text file") { openSourceFile() }
        selectedFileView = addText("No file selected", 13f, Color.WHITE)
        addText("Split after line number(s)", 14f, Color.WHITE, true)
        splitLinesInput = EditText(this).apply {
            hint = "Example: 5000 or 5000, 10000"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 15f
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(42, 42, 42))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            )
        }
        content.addView(splitLinesInput)
        addText("A split after line 5000 puts lines 1–5000 in part 1 and starts part 2 at line 5001.", 12f)
        previewButton = addButton("Preview selected split") { previewSelectedSplit() }
        previewView = addText("Choose a file and enter a split line to preview it.", 12f, Color.LTGRAY)
        markdownCheck = CheckBox(this).apply {
            text = "Export parts as Markdown (.md)"
            setTextColor(Color.WHITE)
            buttonTintList = android.content.res.ColorStateList.valueOf(Color.rgb(29, 185, 84))
            setPadding(0, dp(8), 0, dp(8))
        }
        content.addView(markdownCheck)
        addButton("Choose output folder") { chooseDestinationFolder() }
        destinationView = addText("No output folder selected", 13f, Color.WHITE)
        statusView = addText("Select a file, split line(s), and output folder.", 12f)
        splitButton = addButton("Split and export") { splitAndExport() }
        splitButton.isEnabled = false

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        setContentView(root)
    }

    private fun openSourceFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/*", "application/json", "application/xml"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_SOURCE)
    }

    private fun chooseDestinationFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, REQUEST_DESTINATION)
    }

    @Deprecated("Storage Access Framework result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            REQUEST_SOURCE -> {
                sourceUri = uri
                sourceName = queryDisplayName(uri) ?: "Text file"
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                refreshSelections()
            }
            REQUEST_DESTINATION -> {
                destinationTreeUri = uri
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    )
                }
                refreshSelections()
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun refreshSelections() {
        selectedFileView.text = sourceName.takeIf { it.isNotBlank() }?.let { "Selected file: $it" } ?: "No file selected"
        destinationView.text = destinationTreeUri?.let { "Output folder selected" } ?: "No output folder selected"
        splitButton.isEnabled = sourceUri != null && destinationTreeUri != null && !ioTaskRunning
        previewButton.isEnabled = !ioTaskRunning
    }

    private fun previewSelectedSplit() {
        if (ioTaskRunning) return
        val uri = sourceUri ?: run {
            statusView.text = "Open a text file first."
            return
        }
        val firstBoundary = splitLinesInput.text.toString().split(',').firstOrNull()?.trim()?.toIntOrNull()
        if (firstBoundary == null || firstBoundary < 1) {
            statusView.text = "Enter a valid line number first."
            return
        }

        ioTaskRunning = true
        previewButton.isEnabled = false
        splitButton.isEnabled = false
        statusView.text = "Reading preview…"
        ioExecutor.execute {
            val result: Any = try {
                contentResolver.openInputStream(uri)?.use { stream ->
                    TextFileSplitter.previewLines(
                        InputStreamReader(stream, StandardCharsets.UTF_8),
                        firstBoundary
                    )
                } ?: throw IllegalStateException("Could not open the selected file.")
            } catch (error: Exception) {
                error.message ?: "Could not preview this file."
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (result is List<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val lines = result as List<Pair<Int, String>>
                    previewView.text = lines.joinToString("\n") { (number, line) ->
                        (if (number == firstBoundary) "→ " else "  ") + "$number: $line"
                    }.ifBlank { "No lines found around line $firstBoundary." }
                    statusView.text = "Preview ready. Split point is after line $firstBoundary."
                } else {
                    statusView.text = result as String
                }
                ioTaskRunning = false
                previewButton.isEnabled = true
                splitButton.isEnabled = sourceUri != null && destinationTreeUri != null
            }
        }
    }

    private fun splitAndExport() {
        if (ioTaskRunning) return
        val source = sourceUri ?: return
        val destination = destinationTreeUri ?: return
        val selectedName = sourceName
        val markdown = markdownCheck.isChecked
        val splitInput = splitLinesInput.text.toString()
        ioTaskRunning = true
        statusView.text = "Checking file and split points…"
        previewButton.isEnabled = false
        splitButton.isEnabled = false

        ioExecutor.execute {
            val result: Any = try {
                val totalLines = contentResolver.openInputStream(source)?.use { stream ->
                    TextFileSplitter.countLines(InputStreamReader(stream, StandardCharsets.UTF_8))
                } ?: throw IllegalStateException("Could not read the selected file.")
                val boundaries = TextFileSplitter.parseSplitAfterLines(splitInput, totalLines)
                val names = TextFileSplitter.buildPartNames(selectedName, boundaries.size + 1, markdown)
                val folder = DocumentFile.fromTreeUri(this@TextFileSplitterActivity, destination)
                    ?: throw IllegalStateException("The output folder is no longer available.")
                if (!folder.isDirectory) throw IllegalStateException("Choose a writable output folder.")
                val collision = names.firstOrNull { folder.findFile(it) != null }
                if (collision != null) throw IllegalStateException("$collision already exists. Choose another folder or remove the old parts.")

                val created = mutableListOf<DocumentFile>()
                try {
                    TextFileSplitter.split(
                        InputStreamReader(
                            contentResolver.openInputStream(source)
                                ?: throw IllegalStateException("Could not reopen the selected file."),
                            StandardCharsets.UTF_8
                        ),
                        boundaries
                    ) { part ->
                        val name = names[part - 1]
                        val mime = if (markdown) "text/markdown" else "text/plain"
                        val document = folder.createFile(mime, name)
                            ?: throw IllegalStateException("Could not create $name.")
                        created += document
                        OutputStreamWriter(
                            contentResolver.openOutputStream(document.uri, "w")
                                ?: throw IllegalStateException("Could not write $name."),
                            StandardCharsets.UTF_8
                        )
                    }
                } catch (error: Throwable) {
                    created.forEach { runCatching { it.delete() } }
                    throw error
                }
                names
            } catch (error: Exception) {
                error.message ?: "Split failed. The original file was not changed."
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (result is List<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val names = result as List<String>
                    statusView.text = "Split complete. Created ${names.size} files:\n" + names.joinToString("\n")
                    Toast.makeText(this@TextFileSplitterActivity, "Created ${names.size} parts", Toast.LENGTH_LONG).show()
                } else {
                    statusView.text = result as String
                }
                ioTaskRunning = false
                previewButton.isEnabled = true
                splitButton.isEnabled = sourceUri != null && destinationTreeUri != null
            }
        }
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_SOURCE_URI, sourceUri?.toString())
        outState.putString(STATE_SOURCE_NAME, sourceName)
        outState.putString(STATE_DESTINATION_URI, destinationTreeUri?.toString())
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val REQUEST_SOURCE = 1001
        const val REQUEST_DESTINATION = 1002
        const val STATE_SOURCE_URI = "text_splitter_source_uri"
        const val STATE_SOURCE_NAME = "text_splitter_source_name"
        const val STATE_DESTINATION_URI = "text_splitter_destination_uri"
    }
}
