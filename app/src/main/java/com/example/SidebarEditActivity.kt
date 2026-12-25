package com.example

import com.example.feature.settings.AddElementActivity
import com.example.feature.element.FolderEditTransaction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.text.InputType
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.example.feature.sidebar.SidebarAppsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shura.home.dialogs.LauncherIconPickerDialog
import org.json.JSONArray
import java.util.Collections

internal fun resolveSidebarPickerSelectionIds(
    singleId: String?,
    multipleIds: List<String>?
): List<String> {
    val batch = multipleIds.orEmpty()
    return if (batch.isNotEmpty()) batch else listOfNotNull(singleId)
}

internal fun uniqueSidebarEditorAdditions(existingIds: List<String>, selectedIds: List<String>): List<String> =
    selectedIds.filter { it.isNotBlank() && it !in existingIds }.distinct()

class SidebarEditActivity : ComponentActivity() {

    private data class PendingFolderIconChange(
        val targetId: String,
        val stagingId: String,
        val reset: Boolean
    )

    private data class AppliedFolderIconBackup(
        val targetId: String,
        val backupId: String,
        val hadExisting: Boolean
    )

    private val pendingFolderIconChanges = linkedMapOf<String, PendingFolderIconChange>()

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: EditAdapter
    private lateinit var itemTouchHelper: ItemTouchHelper
    private lateinit var prefs: android.content.SharedPreferences
    val localIds = mutableListOf<String>()
    private var initialLocalIds: List<String> = emptyList()
    private var folderUuid: String? = null
    private var folderEditTransaction: FolderEditTransaction? = null
    private var folderEditCancelled = false
    private var folderSaveSucceeded = false
    private var pageId: String = "default_apps"
    private var folderName: String = "Folder"
    private var folderColor: String = "#444444"
    private var folderStyle: Int = 0
    private var folderNameInput: EditText? = null
    private var folderIconDirty = false
    private var folderIconReset = false
    private var folderIconStagingId: String? = null
    private var folderIconSaveInProgress = false
    private var totalCols = 3
    private var totalRows = 3

    
    private lateinit var manager: SidebarAppsManager
    private lateinit var myPrefKey: String
    private val serviceScope = CoroutineScope(Dispatchers.IO)

    private val folderIconGalleryPicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val stagingId = folderIconStagingId
            if (uri != null && !stagingId.isNullOrBlank() && folderUuid != null && !folderIconSaveInProgress) {
                folderIconSaveInProgress = true
                lifecycleScope.launch {
                    try {
                        val saved = com.example.core.IconCacheManager.saveCustomIconFromUri(
                            this@SidebarEditActivity,
                            stagingId,
                            uri
                        )
                        if (saved != null) {
                            folderIconDirty = true
                            folderIconReset = false
                            Toast.makeText(this@SidebarEditActivity, "Folder icon will update when you Save", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@SidebarEditActivity, "Unable to process that image", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        folderIconSaveInProgress = false
                    }
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        prefs = getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        folderUuid = intent.getStringExtra("FOLDER_UUID")
        folderIconStagingId = folderUuid?.let { "folder_edit_pending_${it}_${System.currentTimeMillis()}" }
        pageId = intent.getStringExtra("PAGE_ID") ?: "default_apps"
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: intent.getStringExtra("HANDLE_ID") ?: "sidebar"
        val handleId = intent.getStringExtra("HANDLE_ID") ?: "sidebar"
        myPrefKey = "sidebar_apps_" + containerId + "_" + pageId
        if (!prefs.contains(myPrefKey) && prefs.contains("sidebar_apps_" + handleId + "_" + pageId)) {
            val legacyVal = prefs.getString("sidebar_apps_" + handleId + "_" + pageId, null)
            if (legacyVal != null) {
                prefs.edit().putString(myPrefKey, legacyVal).apply()
            }
        }
        
        manager = SidebarAppsManager(this, prefs, serviceScope, myPrefKey) {
            runOnUiThread {
                if (::adapter.isInitialized) {
                    adapter.notifyDataSetChanged()
                }
            }
        }
        loadLocalIds()
        initialLocalIds = localIds.toList()
        if (savedInstanceState != null) {
            restorePendingFolderIconChanges(savedInstanceState.getString("PENDING_FOLDER_ICON_OPS"))
        }
        if (folderUuid != null && savedInstanceState != null) {
            savedInstanceState.getStringArrayList("FOLDER_ORIGINAL_CHILD_IDS")?.let { initialLocalIds = it.toList() }
            savedInstanceState.getStringArrayList("FOLDER_PENDING_CHILD_IDS")?.let { restoredIds ->
                localIds.clear()
                localIds.addAll(restoredIds)
                folderName = savedInstanceState.getString("FOLDER_PENDING_NAME") ?: folderName
                folderColor = savedInstanceState.getString("FOLDER_PENDING_COLOR") ?: folderColor
                folderStyle = savedInstanceState.getInt("FOLDER_PENDING_STYLE", folderStyle)
                totalCols = savedInstanceState.getInt("FOLDER_PENDING_COLUMNS", totalCols)
                totalRows = savedInstanceState.getInt("FOLDER_PENDING_ROWS", totalRows)
                folderIconDirty = savedInstanceState.getBoolean("FOLDER_PENDING_ICON_DIRTY", false)
                folderIconReset = savedInstanceState.getBoolean("FOLDER_PENDING_ICON_RESET", false)
                folderIconStagingId = savedInstanceState.getString("FOLDER_ICON_STAGING_ID") ?: folderIconStagingId
                folderEditTransaction?.replaceChildren(localIds)
            }
        }

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (folderIconSaveInProgress) {
                    Toast.makeText(this@SidebarEditActivity, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
                    return
                }
                if (folderUuid != null) {
                    cancelFolderEdit("Back")
                } else {
                    saveIds()
                }
                finish()
            }
        })

        if (folderUuid == null) {
            val containerId = intent.getStringExtra("CONTAINER_ID") ?: intent.getStringExtra("HANDLE_ID") ?: "sidebar"
            val handleId = intent.getStringExtra("HANDLE_ID") ?: "sidebar"
            val c = prefs.getInt("handle_${containerId}_page_${pageId}_columns", prefs.getInt("handle_${handleId}_page_${pageId}_columns", -1))
            if (c == -1) {
                totalCols = prefs.getInt("handle_${containerId}_columns", prefs.getInt("handle_${handleId}_columns", prefs.getInt("sidebar_columns", 3)))
                totalRows = prefs.getInt("handle_${containerId}_rows", prefs.getInt("handle_${handleId}_rows", prefs.getInt("sidebar_rows", 3)))
            } else {
                totalCols = c
                totalRows = prefs.getInt("handle_${containerId}_page_${pageId}_rows", prefs.getInt("handle_${handleId}_page_${pageId}_rows", 3))
            }
        }

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setPadding(32, 32, 32, 32)
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.BLACK)
        }        // Header
        val fullHeaderLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, 8)
        }

        if (folderUuid != null) {
            val nameLabel = TextView(this).apply {
                text = "Folder name"
                setTextColor(Color.LTGRAY)
                textSize = 12f
            }
            val nameInput = EditText(this).apply {
                setText(folderName)
                setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY)
                hint = "Folder name"
                isSingleLine = true
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                setPadding((10 * resources.displayMetrics.density).toInt(), 0, (10 * resources.displayMetrics.density).toInt(), 0)
                setBackgroundColor(Color.parseColor("#292929"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (48 * resources.displayMetrics.density).toInt()
                )
            }
            folderNameInput = nameInput
            fullHeaderLayout.addView(nameLabel)
            fullHeaderLayout.addView(nameInput)
        }

        val controlsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 4)
        }
        
        val colsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        colsLayout.addView(TextView(this).apply { text = "Cols: "; textSize = 12f; setTextColor(Color.LTGRAY) })
        val btnColMinus = Button(this).apply { text = "-"; textSize = 14f; setPadding(0, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(80, 80); setOnClickListener { if (totalCols > 1) { totalCols--; updateColsDisplay(); updateGrid() } } }
        val tvCols = TextView(this).apply { id = 101; setTextColor(Color.WHITE); textSize = 14f; setPadding(8, 0, 8, 0); text = totalCols.toString() }
        val btnColPlus = Button(this).apply { text = "+"; textSize = 14f; setPadding(0, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(80, 80); setOnClickListener { totalCols++; updateColsDisplay(); updateGrid() } }
        colsLayout.addView(btnColMinus); colsLayout.addView(tvCols); colsLayout.addView(btnColPlus)
        controlsLayout.addView(colsLayout)
        
        val rowsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowsLayout.addView(TextView(this).apply { text = "Rows: "; textSize = 12f; setTextColor(Color.LTGRAY) })
        val btnRowMinus = Button(this).apply { text = "-"; textSize = 14f; setPadding(0, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(80, 80); setOnClickListener { if (totalRows > 1) { totalRows--; updateRowsDisplay() } } }
        val tvRows = TextView(this).apply { id = 102; setTextColor(Color.WHITE); textSize = 14f; setPadding(8, 0, 8, 0); text = totalRows.toString() }
        val btnRowPlus = Button(this).apply { text = "+"; textSize = 14f; setPadding(0, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(80, 80); setOnClickListener { totalRows++; updateRowsDisplay() } }
        rowsLayout.addView(btnRowMinus); rowsLayout.addView(tvRows); rowsLayout.addView(btnRowPlus)
        controlsLayout.addView(rowsLayout)
        fullHeaderLayout.addView(controlsLayout)

        val buttonsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            gravity = Gravity.CENTER_VERTICAL
        }

        fun createSmallBtn(txt: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = txt
                textSize = 10f
                setPadding(4, 0, 4, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onClick() }
            }
        }

        val btnAdd = createSmallBtn("Add") {
            val editorContainerId = this@SidebarEditActivity.intent.getStringExtra("CONTAINER_ID")
                ?: this@SidebarEditActivity.intent.getStringExtra("HANDLE_ID")
                ?: "sidebar"
            val addIntent = Intent(this@SidebarEditActivity, AddElementActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", editorContainerId)
                putExtra("PAGE_TYPE", this@SidebarEditActivity.intent.getStringExtra("PAGE_TYPE") ?: "apps")
                putExtra("IS_HYBRID_GRID", false)
                putExtra("MULTI_ADD_SESSION", true)
                if (folderUuid != null) {
                    // Retain the legacy folder flag for compatibility with existing callers.
                    putExtra("FOLDER_MULTI_ADD_SESSION", true)
                    putExtra("FOLDER_UUID", folderUuid)
                }
            }
            startActivityForResult(addIntent, 100)
        }
        val btnEmpty = createSmallBtn("Empty") {
            localIds.add("spacer:${System.currentTimeMillis()}:{\"heightDp\":56}")
            adapter.notifyItemInserted(localIds.size - 1)
        }
        val btnSave = createSmallBtn("Save") {
            if (saveIds()) finish()
        }
        val btnCancel = createSmallBtn("Cancel") {
            if (folderIconSaveInProgress) {
                Toast.makeText(this, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
            } else {
                if (folderUuid != null) cancelFolderEdit("Cancel")
                finish()
            }
        }
        val btnChangeFolderIcon = if (folderUuid != null) createSmallBtn("Change Icon") {
            if (folderIconSaveInProgress) {
                Toast.makeText(this, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
            } else {
                val stagingId = folderIconStagingId
                    ?: "folder_edit_pending_${folderUuid}_${System.nanoTime()}".also { folderIconStagingId = it }
                LauncherIconPickerDialog.show(
                    activity = this@SidebarEditActivity,
                    onChooseImage = { folderIconGalleryPicker.launch("image/*") },
                    onIconSelected = { bitmap ->
                        if (folderIconSaveInProgress) {
                            Toast.makeText(this@SidebarEditActivity, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
                        } else {
                            folderIconSaveInProgress = true
                            lifecycleScope.launch {
                                try {
                                    val saved = com.example.core.IconCacheManager.saveCustomIconFromBitmap(
                                        this@SidebarEditActivity,
                                        stagingId,
                                        bitmap
                                    )
                                    if (saved != null) {
                                        folderIconDirty = true
                                        folderIconReset = false
                                        Toast.makeText(this@SidebarEditActivity, "Folder icon will update when you Save", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(this@SidebarEditActivity, "Unable to save that icon", Toast.LENGTH_SHORT).show()
                                    }
                                } finally {
                                    folderIconSaveInProgress = false
                                }
                            }
                        }
                    },
                    onReset = {
                        com.example.core.IconCacheManager.removeCustomIcon(this@SidebarEditActivity, stagingId)
                        folderIconDirty = true
                        folderIconReset = true
                        Toast.makeText(this@SidebarEditActivity, "Folder icon will reset when you Save", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        } else null

        buttonsLayout.addView(btnAdd)
        btnChangeFolderIcon?.let { buttonsLayout.addView(it) }
        if (folderUuid == null) buttonsLayout.addView(btnEmpty)
        buttonsLayout.addView(btnSave)
        buttonsLayout.addView(btnCancel)
        fullHeaderLayout.addView(buttonsLayout)
        
        mainLayout.addView(fullHeaderLayout)


        adapter = EditAdapter()
        recyclerView = RecyclerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            layoutManager = GridLayoutManager(this@SidebarEditActivity, totalCols)
            this.adapter = this@SidebarEditActivity.adapter
        }
        mainLayout.addView(recyclerView)

        setContentView(mainLayout)
        setupItemTouchHelper()
    }
    
    private fun serializePendingFolderIconChanges(includeOwn: Boolean = true): String {
        val changes = LinkedHashMap(pendingFolderIconChanges)
        if (includeOwn && folderIconDirty && folderUuid != null) {
            val targetId = "folder:$folderUuid"
            val stagingId = folderIconStagingId ?: "folder_edit_pending_${folderUuid}_${System.nanoTime()}".also { folderIconStagingId = it }
            changes[targetId] = PendingFolderIconChange(targetId, stagingId, folderIconReset)
        }
        return JSONArray().apply {
            changes.values.forEach { change ->
                put(org.json.JSONObject().apply {
                    put("targetId", change.targetId)
                    put("stagingId", change.stagingId)
                    put("reset", change.reset)
                })
            }
        }.toString()
    }

    private fun restorePendingFolderIconChanges(encoded: String?) {
        pendingFolderIconChanges.clear()
        if (encoded.isNullOrBlank()) return
        try {
            val array = JSONArray(encoded)
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val targetId = item.optString("targetId")
                val stagingId = item.optString("stagingId")
                if (targetId.isNotBlank() && stagingId.isNotBlank()) {
                    pendingFolderIconChanges[targetId] = PendingFolderIconChange(
                        targetId,
                        stagingId,
                        item.optBoolean("reset", false)
                    )
                }
            }
        } catch (_: Exception) {
            com.example.core.LogKeeper.writeLog("FolderElement", "Unable to restore pending nested Folder icon operations")
        }
    }

    private fun mergePendingFolderIconChanges(encoded: String?) {
        if (encoded.isNullOrBlank()) return
        val incoming = linkedMapOf<String, PendingFolderIconChange>()
        val previous = pendingFolderIconChanges.toMap()
        restorePendingFolderIconChanges(encoded)
        incoming.putAll(pendingFolderIconChanges)
        pendingFolderIconChanges.clear()
        pendingFolderIconChanges.putAll(previous)
        incoming.forEach { (targetId, change) ->
            val replaced = pendingFolderIconChanges.put(targetId, change)
            if (replaced != null && replaced.stagingId != change.stagingId) {
                com.example.core.IconCacheManager.removeCustomIcon(this, replaced.stagingId)
            }
        }
    }

    private fun applyPendingFolderIconChanges(): List<AppliedFolderIconBackup>? {
        val changes = linkedMapOf<String, PendingFolderIconChange>()
        changes.putAll(pendingFolderIconChanges)
        if (folderIconDirty && folderUuid != null) {
            val targetId = "folder:$folderUuid"
            val stagingId = folderIconStagingId ?: "folder_edit_pending_${folderUuid}_${System.nanoTime()}".also { folderIconStagingId = it }
            changes[targetId] = PendingFolderIconChange(targetId, stagingId, folderIconReset)
        }

        val backups = mutableListOf<AppliedFolderIconBackup>()
        for ((index, change) in changes.values.withIndex()) {
            val targetFile = com.example.core.IconCacheManager.getCustomIconFile(this, change.targetId)
            val hadExisting = targetFile.isFile && targetFile.length() > 0L
            val backupId = "folder_icon_backup_${change.targetId.hashCode()}_${System.currentTimeMillis()}_$index"
            if (hadExisting && !com.example.core.IconCacheManager.copyCustomIcon(this, change.targetId, backupId)) {
                rollbackFolderIconChanges(backups)
                return null
            }
            val backup = AppliedFolderIconBackup(change.targetId, backupId, hadExisting)
            backups.add(backup)

            val applied = if (change.reset) {
                com.example.core.IconCacheManager.removeCustomIcon(this, change.targetId)
                true
            } else {
                com.example.core.IconCacheManager.copyCustomIcon(this, change.stagingId, change.targetId)
            }
            if (!applied) {
                rollbackFolderIconChanges(backups)
                return null
            }
        }
        return backups
    }

    private fun rollbackFolderIconChanges(backups: List<AppliedFolderIconBackup>) {
        backups.asReversed().forEach { backup ->
            if (backup.hadExisting) {
                com.example.core.IconCacheManager.copyCustomIcon(this, backup.backupId, backup.targetId)
            } else {
                com.example.core.IconCacheManager.removeCustomIcon(this, backup.targetId)
            }
            com.example.core.IconCacheManager.removeCustomIcon(this, backup.backupId)
        }
    }

    private fun finalizeFolderIconChanges(backups: List<AppliedFolderIconBackup>) {
        backups.forEach { com.example.core.IconCacheManager.removeCustomIcon(this, it.backupId) }
        pendingFolderIconChanges.values.forEach {
            com.example.core.IconCacheManager.removeCustomIcon(this, it.stagingId)
        }
        folderIconStagingId?.let { com.example.core.IconCacheManager.removeCustomIcon(this, it) }
        pendingFolderIconChanges.clear()
        folderIconDirty = false
        folderIconReset = false
    }

    private fun discardPendingFolderIcon() {
        folderIconStagingId?.let { com.example.core.IconCacheManager.removeCustomIcon(this, it) }
        pendingFolderIconChanges.values.forEach {
            com.example.core.IconCacheManager.removeCustomIcon(this, it.stagingId)
        }
        pendingFolderIconChanges.clear()
        folderIconDirty = false
        folderIconReset = false
    }

    private fun cancelFolderEdit(source: String) {
        if (folderIconSaveInProgress) {
            Toast.makeText(this, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
            return
        }
        if (folderUuid == null) return
        discardPendingFolderIcon()
        folderEditCancelled = true
        val pendingCount = localIds.size
        folderEditTransaction?.cancel()
        setResult(RESULT_CANCELED)
        com.example.core.LogKeeper.writeLog(
            "FolderElement",
            "discarded pending folder edit via $source; pendingChildCount=$pendingCount; parent unchanged"
        )
    }

    override fun finish() {
        if (folderIconSaveInProgress) {
            Toast.makeText(this, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
            return
        }
        if (folderUuid != null &&
            !folderSaveSucceeded &&
            !folderEditCancelled
        ) {
            folderEditCancelled = true
            folderEditTransaction?.cancel()
            discardPendingFolderIcon()
            setResult(RESULT_CANCELED)
            com.example.core.LogKeeper.writeLog(
                "FolderElement",
                "discarded pending folder edit on finish; parent unchanged"
            )
        } else if (folderUuid == null && pendingFolderIconChanges.isNotEmpty()) {
            // A root Sidebar editor may own staged icon operations from a nested Folder editor.
            // If its own save did not commit them, remove the temporary files on exit.
            discardPendingFolderIcon()
        }
        super.finish()
    }

    private fun updateColsDisplay() {
        findViewById<TextView>(101)?.text = totalCols.toString()
    }
    private fun updateRowsDisplay() {
        findViewById<TextView>(102)?.text = totalRows.toString()
    }
    private fun updateGrid() {
        if (::recyclerView.isInitialized) {
            recyclerView.layoutManager = GridLayoutManager(this, totalCols)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("PENDING_FOLDER_ICON_OPS", serializePendingFolderIconChanges(includeOwn = false))
        if (folderUuid != null) {
            outState.putStringArrayList("FOLDER_ORIGINAL_CHILD_IDS", ArrayList(initialLocalIds))
            outState.putStringArrayList("FOLDER_PENDING_CHILD_IDS", ArrayList(localIds))
            outState.putString("FOLDER_PENDING_NAME", folderNameInput?.text?.toString() ?: folderName)
            outState.putString("FOLDER_PENDING_COLOR", folderColor)
            outState.putBoolean("FOLDER_PENDING_ICON_DIRTY", folderIconDirty)
            outState.putBoolean("FOLDER_PENDING_ICON_RESET", folderIconReset)
            outState.putString("FOLDER_ICON_STAGING_ID", folderIconStagingId)
            outState.putInt("FOLDER_PENDING_STYLE", folderStyle)
            outState.putInt("FOLDER_PENDING_COLUMNS", totalCols)
            outState.putInt("FOLDER_PENDING_ROWS", totalRows)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        com.example.core.LogKeeper.log(
            this,
            "MiniAppLaunchRouting",
            "ROUTING_DIAG: SIDEBAR_EDIT_ON_ACTIVITY_RESULT req=$requestCode res=$resultCode id=${data?.getStringExtra("ELEMENT_ID")} pageId=$pageId"
        )
        if (requestCode == 300 && folderUuid != null) {
            if (resultCode == RESULT_OK) {
                folderIconDirty = true
                folderIconReset = data?.getBooleanExtra("ICON_RESET", false) == true
                Toast.makeText(
                    this,
                    if (folderIconReset) "Folder icon will reset when you Save" else "Folder icon will update when you Save",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        if (requestCode == 100 && resultCode == RESULT_OK) {
            if (data?.getBooleanExtra("ELEMENTS_SAVED_DIRECTLY", false) == true) {
                // Apps Grid additions were committed as each item was selected.
                // Reload the editor model so a later reorder/remove/save cannot overwrite them.
                loadLocalIds()
                adapter.notifyDataSetChanged()
                com.example.core.LogKeeper.writeLog(
                    "SidebarEdit",
                    "reloaded ${localIds.size} Apps Grid elements after continuous Add Element session"
                )
                return
            }
            val selectedIds = resolveSidebarPickerSelectionIds(
                data?.getStringExtra("ELEMENT_ID"),
                data?.getStringArrayListExtra("ELEMENT_IDS")
            )
            val additions = uniqueSidebarEditorAdditions(localIds, selectedIds)
                .map { com.example.feature.element.ElementPlacementHelper.assignInstanceIfNote(it) }
            if (additions.isNotEmpty()) {
                val insertAt = localIds.size
                localIds.addAll(additions)
                adapter.notifyItemRangeInserted(insertAt, additions.size)
                if (folderUuid == null) saveIds()
                if (folderUuid != null) {
                    com.example.core.LogKeeper.writeLog(
                        "FolderElement",
                        "added ${additions.size} children in one picker session; child count after adding: ${localIds.size}"
                    )
                } else {
                    com.example.core.LogKeeper.writeLog(
                        "SidebarEdit",
                        "added ${additions.size} elements to ${myPrefKey}; total=${localIds.size}"
                    )
                }
            }
        } else if (requestCode == 200 && resultCode == RESULT_OK && data != null) {
            val updatedFolder = data.getStringExtra("UPDATED_FOLDER")
            val uuid = data.getStringExtra("FOLDER_UUID")
            if (updatedFolder != null && uuid != null) {
                val index = localIds.indexOfFirst {
                    val itemUuid = it.removePrefix("folder:").substringBefore(":")
                    itemUuid == uuid
                }
                if (index != -1) {
                    val oldCount = com.example.feature.sidebar.extractChildCountFromFolderId(localIds[index])
                    val newCount = com.example.feature.sidebar.extractChildCountFromFolderId(updatedFolder)
                    com.example.core.LogKeeper.writeLog("FolderElement", "folder UUID being edited: $uuid")
                    com.example.core.LogKeeper.writeLog("FolderElement", "child count before editing: $oldCount")
                    com.example.core.LogKeeper.writeLog("FolderElement", "child count after adding/removing: $newCount")
                    com.example.core.LogKeeper.writeLog("FolderElement", "folder replacement in the parent page: replacing index $index in Apps page with $newCount children")
                    localIds[index] = updatedFolder
                    mergePendingFolderIconChanges(data.getStringExtra("PENDING_FOLDER_ICON_OPS"))
                    adapter.notifyItemChanged(index)
                    if (folderUuid == null) saveIds()
                    com.example.core.LogKeeper.writeLog(
                        "FolderElement",
                        if (folderUuid == null) "committed child count: $newCount" else "updated nested folder provisionally; child count: $newCount"
                    )
                }
            }
        }
    }

    private fun loadLocalIds() {
        localIds.clear()
        val fullFolderId = intent.getStringExtra("FOLDER_FULL_ID")
        if (folderUuid != null) {
            val currentFolderUuid = folderUuid ?: return
            var folderDataStr: String? = null
            val folderItems = mutableListOf<String>()

            // 1. Authoritative: use the fullFolderId passed directly from parent page
            if (fullFolderId != null && fullFolderId.startsWith("folder:")) {
                try {
                    val parts = fullFolderId.split(":", limit = 3)
                    if (parts.size >= 3 && parts[2].trim().startsWith("{")) {
                        folderDataStr = parts[2]
                        val obj = org.json.JSONObject(folderDataStr)
                        val arr = obj.optJSONArray("items") ?: org.json.JSONArray()
                        for (j in 0 until arr.length()) folderItems.add(arr.getString(j))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 2. Fallback: only if FOLDER_FULL_ID was not passed or had no JSON, look up in page storage
            if (folderDataStr == null) {
                val isHybrid = intent.getBooleanExtra("IS_HYBRID_GRID", false) || prefs.contains("hybrid_grid_$pageId")
                val pageKeys = if (isHybrid) {
                    listOf("hybrid_grid_$pageId")
                } else {
                    listOfNotNull(myPrefKey, "sidebar_apps_$pageId", "sidebar_apps")
                }
                for (key in pageKeys) {
                    val jsonStr = prefs.getString(key, null) ?: continue
                    try {
                        val arr = JSONArray(jsonStr)
                        for (i in 0 until arr.length()) {
                            val itemStr = if (arr.optJSONObject(i) != null) {
                                arr.getJSONObject(i).optString("id", "")
                            } else {
                                arr.getString(i)
                            }
                            val itemUuid = itemStr.removePrefix("folder:").substringBefore(":")
                            if (itemUuid == folderUuid) {
                                val parts = itemStr.split(":", limit = 3)
                                if (parts.size >= 3 && parts[2].trim().startsWith("{")) {
                                    folderDataStr = parts[2]
                                    val obj = org.json.JSONObject(folderDataStr)
                                    val iArr = obj.optJSONArray("items") ?: org.json.JSONArray()
                                    for (j in 0 until iArr.length()) folderItems.add(iArr.getString(j))
                                    break
                                }
                            }
                        }
                        if (folderDataStr != null) break
                    } catch (_: Exception) {}
                }
            }

            if (folderDataStr != null) {
                try {
                    val obj = org.json.JSONObject(folderDataStr)
                    folderName = obj.optString("name", "Folder")
                    folderColor = obj.optString("colorHex", "#444444")
                    folderStyle = obj.optInt("folderStyle", 0)
                    totalCols = obj.optInt("popupColumns", 0)
                    if (totalCols <= 0) totalCols = prefs.getInt("sidebar_columns", 3)
                    totalRows = obj.optInt("popupRows", 0)
                    localIds.addAll(folderItems)
                } catch (e: Exception) {
                    com.example.core.LogKeeper.writeLog("FolderElement", "Error parsing folder $folderUuid: ${e.message}")
                }
            }
            folderEditTransaction = FolderEditTransaction(
                folderUuid = currentFolderUuid,
                originalFolderJson = folderDataStr,
                initialChildren = localIds
            )
            com.example.core.LogKeeper.writeLog("FolderElement", "folder UUID being edited: $folderUuid")
            com.example.core.LogKeeper.writeLog("FolderElement", "child count before editing: ${localIds.size}")
        } else {
            var jsonStr = prefs.getString(myPrefKey, null)
            if (jsonStr == null) {
                val containerId = intent.getStringExtra("CONTAINER_ID") ?: intent.getStringExtra("HANDLE_ID") ?: "sidebar"
                val isDefaultContainer = (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1")
                if (isDefaultContainer) {
                    // Fallback to legacy/general keys only if default container
                    jsonStr = prefs.getString("sidebar_apps_${pageId}", null)
                        ?: prefs.getString("sidebar_apps", null)
                }
            }
            if (jsonStr != null && jsonStr.isNotEmpty()) {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    localIds.add(arr.getString(i))
                }
            }
        }
    }

    private fun folderUuidFromSerializedId(id: String): String? {
        if (!id.startsWith("folder:")) return null
        return id.removePrefix("folder:").substringBefore(":").takeIf { it.isNotBlank() }
    }

    private fun replaceFolderRecursively(items: JSONArray, targetUuid: String, replacementId: String): Boolean {
        for (index in 0 until items.length()) {
            val raw = items.opt(index)
            val currentId = if (raw is org.json.JSONObject) raw.optString("id") else raw?.toString().orEmpty()
            val currentUuid = folderUuidFromSerializedId(currentId)
            if (currentUuid == targetUuid) {
                if (raw is org.json.JSONObject) {
                    items.put(index, org.json.JSONObject(raw.toString()).put("id", replacementId))
                } else {
                    items.put(index, replacementId)
                }
                return true
            }

            if (currentUuid != null) {
                val parentJson = currentId.split(":", limit = 3).getOrNull(2) ?: continue
                val parentObject = try {
                    org.json.JSONObject(parentJson)
                } catch (_: Exception) {
                    continue
                }
                val children = parentObject.optJSONArray("items") ?: continue
                if (replaceFolderRecursively(children, targetUuid, replacementId)) {
                    parentObject.put("items", children)
                    val updatedParentId = "folder:$currentUuid:$parentObject"
                    if (raw is org.json.JSONObject) {
                        items.put(index, org.json.JSONObject(raw.toString()).put("id", updatedParentId))
                    } else {
                        items.put(index, updatedParentId)
                    }
                    return true
                }
            }
        }
        return false
    }

    private fun persistStandaloneFolderUpdate(updatedFolderId: String): Boolean {
        val folderLockId = intent.getStringExtra("FOLDER_FULL_ID") ?: folderUuid?.let { "folder:$it" }
        if (!folderLockId.isNullOrBlank() && com.example.core.SidebarElementLockStore.isLockedBlocking(this, folderLockId)) {
            Toast.makeText(this, "Unlock this Folder before editing it", Toast.LENGTH_SHORT).show()
            return false
        }
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: intent.getStringExtra("HANDLE_ID") ?: "sidebar"
        val isDefaultContainer = containerId == "sidebar" ||
            containerId == "handle_1_swipe_left" || containerId == "handle_1"

        if (intent.getBooleanExtra("FOLDER_PARENT_HYBRID_GRID", false)) {
            // Hybrid Grid stores each cell as an object; preserve its span and coordinates.
            val gridKey = "handle_${containerId}_hybrid_grid_${pageId}"
            val alternateGridKey = "${containerId}_hybrid_grid_${pageId}"
            val legacyGridKey = "hybrid_grid_${pageId}"
            val existingGridJson = prefs.getString(gridKey, null)
                ?: (if (containerId.startsWith("handle_")) prefs.getString(alternateGridKey, null) else null)
                ?: (if (isDefaultContainer) prefs.getString(legacyGridKey, null) else null)
                ?: "[]"
            val gridArray = try {
                JSONArray(existingGridJson)
            } catch (_: Exception) {
                return false
            }
            val targetUuid = folderUuidFromSerializedId(updatedFolderId) ?: return false
            if (!replaceFolderRecursively(gridArray, targetUuid, updatedFolderId)) return false
            val gridJson = gridArray.toString()
            val editor = prefs.edit().putString(gridKey, gridJson)
            if (isDefaultContainer) editor.putString(legacyGridKey, gridJson)
            if (!editor.commit()) return false
            try {
                sendBroadcast(Intent("ELEMENT_ADDED_TO_HYBRID").apply {
                    putExtra("PAGE_ID", pageId)
                    putExtra("CONTAINER_ID", containerId)
                    setPackage(packageName)
                })
            } catch (error: Exception) {
                com.example.core.LogKeeper.writeLog("FolderElement", "Hybrid Grid folder persisted but refresh broadcast failed: ${error.message}")
            }
            return true
        }

        val rootArray = try {
            JSONArray(prefs.getString(myPrefKey, "[]") ?: "[]")
        } catch (_: Exception) {
            return false
        }
        val targetUuid = folderUuidFromSerializedId(updatedFolderId) ?: return false
        if (!replaceFolderRecursively(rootArray, targetUuid, updatedFolderId)) return false

        val appsJson = rootArray.toString()
        val editor = prefs.edit().putString(myPrefKey, appsJson)
        if (isDefaultContainer) editor.putString("sidebar_apps_$pageId", appsJson)
        if (!editor.commit()) return false

        try {
            com.example.core.OverlaySyncManager.syncString(this, myPrefKey, appsJson)
            if (isDefaultContainer) {
                com.example.core.OverlaySyncManager.syncString(this, "sidebar_apps_$pageId", appsJson)
            }
        } catch (error: Exception) {
            com.example.core.LogKeeper.writeLog("FolderElement", "Folder persisted but overlay sync failed: ${error.message}")
        }
        return true
    }

    private fun saveIds(): Boolean {
        val folderLockId = folderUuid?.let { "folder:$it" }
        if (!folderLockId.isNullOrBlank() && com.example.core.SidebarElementLockStore.isLockedBlocking(this, folderLockId)) {
            Toast.makeText(this, "Unlock this Folder before editing it", Toast.LENGTH_SHORT).show()
            return false
        }
        if (com.example.core.SidebarElementLockStore.hasLockedElementMutation(this, initialLocalIds, localIds)) {
            Toast.makeText(this, "Unlock the affected Sidebar element before moving, removing, or editing it", Toast.LENGTH_SHORT).show()
            return false
        }
        val lockedNestedFolderIconChange = pendingFolderIconChanges.values.firstOrNull {
            com.example.core.SidebarElementLockStore.isLockedBlocking(this, it.targetId)
        }
        if (lockedNestedFolderIconChange != null) {
            Toast.makeText(this, "Unlock the nested Folder before changing its icon", Toast.LENGTH_SHORT).show()
            return false
        }
        if (folderIconSaveInProgress) {
            Toast.makeText(this, "Please wait for the folder icon to finish saving", Toast.LENGTH_SHORT).show()
            return false
        }
        val arr = JSONArray()
        localIds.forEach { arr.put(it) }

        if (folderUuid != null) {
            val currentFolderUuid = folderUuid ?: return false
            folderName = folderNameInput?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: folderName
            val deferIconChanges = intent.getBooleanExtra("FOLDER_ICON_DEFER_TO_PARENT", false)
            val iconBackups = if (deferIconChanges) {
                emptyList()
            } else {
                applyPendingFolderIconChanges()
            }
            if (!deferIconChanges && iconBackups == null) {
                Toast.makeText(this, "Could not save Folder icons. No Folder changes were committed.", Toast.LENGTH_LONG).show()
                return false
            }

            val transaction = folderEditTransaction ?: FolderEditTransaction(
                folderUuid = currentFolderUuid,
                originalFolderJson = null,
                initialChildren = localIds
            )
            transaction.replaceChildren(localIds)
            folderEditTransaction = transaction
            val newItemStr = try {
                transaction.commit(
                    name = folderName,
                    colorHex = folderColor,
                    folderStyle = folderStyle,
                    popupColumns = totalCols,
                    popupRows = totalRows
                )
            } catch (error: Exception) {
                if (!deferIconChanges) rollbackFolderIconChanges(iconBackups.orEmpty())
                Toast.makeText(this, "Could not prepare the Folder changes.", Toast.LENGTH_LONG).show()
                return false
            }

            if (intent.getBooleanExtra("FOLDER_COMMIT_DIRECT", false)) {
                if (!persistStandaloneFolderUpdate(newItemStr)) {
                    if (!deferIconChanges) rollbackFolderIconChanges(iconBackups.orEmpty())
                    Toast.makeText(this, "Could not update the Folder in its parent. Nothing was committed.", Toast.LENGTH_LONG).show()
                    return false
                }
                setResult(RESULT_OK)
            } else {
                val resultIntent = Intent().apply {
                    putExtra("UPDATED_FOLDER", newItemStr)
                    putExtra("FOLDER_UUID", folderUuid)
                    if (deferIconChanges) {
                        putExtra("PENDING_FOLDER_ICON_OPS", serializePendingFolderIconChanges())
                    }
                }
                setResult(RESULT_OK, resultIntent)
            }

            if (!deferIconChanges) finalizeFolderIconChanges(iconBackups.orEmpty())
            folderSaveSucceeded = true
            com.example.core.LogKeeper.writeLog(
                "FolderElement",
                "explicitly saved child count: ${localIds.size}; deferredIconChanges=$deferIconChanges"
            )
        } else {
            val iconBackups = if (pendingFolderIconChanges.isNotEmpty()) {
                applyPendingFolderIconChanges()
            } else {
                emptyList()
            }
            if (iconBackups == null) {
                Toast.makeText(this, "Could not save nested Folder icons. No Sidebar changes were committed.", Toast.LENGTH_LONG).show()
                return false
            }

            val containerId = intent.getStringExtra("CONTAINER_ID") ?: intent.getStringExtra("HANDLE_ID") ?: "sidebar"
            val handleId = intent.getStringExtra("HANDLE_ID") ?: "sidebar"
            val isDefaultContainer = containerId == "sidebar" ||
                containerId == "handle_1_swipe_left" || containerId == "handle_1"
            val appsJson = arr.toString()
            val editor = prefs.edit().putString(myPrefKey, appsJson)
            if (isDefaultContainer) editor.putString("sidebar_apps_$pageId", appsJson)
            editor.putInt("handle_${containerId}_page_${pageId}_columns", totalCols)
                .putInt("handle_${containerId}_page_${pageId}_rows", totalRows)
            if (containerId != handleId) {
                editor.putInt("handle_${handleId}_page_${pageId}_columns", totalCols)
                editor.putInt("handle_${handleId}_page_${pageId}_rows", totalRows)
            }
            if (!editor.commit()) {
                rollbackFolderIconChanges(iconBackups)
                com.example.core.LogKeeper.writeLog(
                    "SidebarEdit",
                    "PERSISTENCE_FAILURE key=$myPrefKey pageId=$pageId containerId=$containerId count=${localIds.size}"
                )
                Toast.makeText(this, "Could not save Sidebar changes.", Toast.LENGTH_LONG).show()
                return false
            }

            com.example.core.OverlaySyncManager.syncString(this, myPrefKey, appsJson)
            if (isDefaultContainer) {
                com.example.core.OverlaySyncManager.syncString(this, "sidebar_apps_$pageId", appsJson)
            }
            com.example.core.OverlaySyncManager.syncInt(this, "handle_${containerId}_page_${pageId}_columns", totalCols)
            com.example.core.OverlaySyncManager.syncInt(this, "handle_${containerId}_page_${pageId}_rows", totalRows)
            if (containerId != handleId) {
                com.example.core.OverlaySyncManager.syncInt(this, "handle_${handleId}_page_${pageId}_columns", totalCols)
                com.example.core.OverlaySyncManager.syncInt(this, "handle_${handleId}_page_${pageId}_rows", totalRows)
            }
            finalizeFolderIconChanges(iconBackups)
            com.example.util.AppLogger.d("SidebarEdit", "Saved ${localIds.size} items to apps grid.")
        }

        try {
            sendBroadcast(Intent(com.example.core.HandleService.ACTION_RELOAD_HANDLES))
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return true
    }

    private fun setupItemTouchHelper() {
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.bindingAdapterPosition
                val toPos = target.bindingAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                Collections.swap(localIds, fromPos, toPos)
                adapter.notifyItemMoved(fromPos, toPos)
                return true
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                if (folderUuid == null) saveIds()
                if (folderUuid != null) {
                    com.example.core.LogKeeper.writeLog("FolderElement", "child count after adding/removing: ${localIds.size}")
                }
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
            override fun isLongPressDragEnabled(): Boolean = false
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper.attachToRecyclerView(recyclerView)
    }

    inner class EditAdapter : RecyclerView.Adapter<EditAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val iconView: ImageView = view.findViewById(1)
            val nameView: TextView = view.findViewById(2)
            val btnRemove: ImageView = view.findViewById(3)
            val dragHandle: ImageView = view.findViewById(4)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val density = resources.displayMetrics.density
            val layout = FrameLayout(this@SidebarEditActivity).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (72 * density).toInt()
                )
                setPadding((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
            }
            
            val contentLayout = LinearLayout(this@SidebarEditActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#33FFFFFF"))
            }

            val iconView = ImageView(this@SidebarEditActivity).apply {
                id = 1
                layoutParams = LinearLayout.LayoutParams((32 * density).toInt(), (32 * density).toInt())
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            val nameView = TextView(this@SidebarEditActivity).apply {
                id = 2
                setTextColor(Color.WHITE)
                textSize = 10f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (4 * density).toInt()
                }
                maxLines = 1
            }

            contentLayout.addView(iconView)
            contentLayout.addView(nameView)
            
            val dragHandle = ImageView(this@SidebarEditActivity).apply {
                id = 4
                setImageResource(android.R.drawable.ic_menu_sort_by_size)
                layoutParams = FrameLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
                setColorFilter(Color.WHITE)
                contentDescription = "Drag to reorder"
            }

            val btnRemove = ImageView(this@SidebarEditActivity).apply {
                id = 3
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                layoutParams = FrameLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()).apply {
                    gravity = Gravity.TOP or Gravity.END
                }
                setColorFilter(Color.RED)
            }

            layout.addView(contentLayout)
            layout.addView(dragHandle)
            layout.addView(btnRemove)

            return ViewHolder(layout)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val id = localIds[position]
            
            if (id.startsWith("empty:")) {
                holder.iconView.setImageDrawable(null)
                holder.nameView.text = "Empty Space"
            } else {
                serviceScope.launch {
                    val item = manager.parseId(id)
                    val iconBitmap = manager.getIconBitmap(id)
                    withContext(Dispatchers.Main) {
                        if (item != null) {
                            holder.nameView.text = item.label
                        } else {
                            holder.nameView.text = "Unknown"
                        }
                        holder.iconView.tag = id
                        if (item is com.example.feature.sidebar.SidebarItem.Folder) {
                            holder.iconView.clearColorFilter()
                            holder.iconView.setBackgroundColor(Color.TRANSPARENT)
                            if (iconBitmap != null) {
                                holder.iconView.setImageBitmap(iconBitmap)
                            } else {
                                val cHex = try { Color.parseColor(item.colorHex) } catch(e:Exception){ Color.parseColor("#00BFA5") }
                                val iconC = Color.WHITE
                                val miniIcons = item.items.take(9).mapNotNull { manager.getIconBitmap(it) }
                                holder.iconView.setImageDrawable(com.example.feature.sidebar.FolderStyleDrawable(item.folderStyle, cHex, iconC, miniIcons))
                            }
                        } else if (iconBitmap != null) {
                            holder.iconView.setImageBitmap(iconBitmap)
                        } else {
                            holder.iconView.setImageResource(android.R.drawable.sym_def_app_icon)
                            if (item is com.example.feature.sidebar.SidebarItem.App) {
                                val loaded = manager.loadIcon(item.packageName)
                                if (loaded != null && holder.iconView.tag == id) {
                                    holder.iconView.setImageBitmap(loaded)
                                }
                            } else if (item is com.example.feature.sidebar.SidebarItem.IntentAction) {
                                var customIconLoaded = false
                                if (item.iconPath != null) {
                                    try {
                                        val file = java.io.File(item.iconPath)
                                        if (file.exists()) {
                                            val bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                                            if (bmp != null && holder.iconView.tag == id) {
                                                holder.iconView.setImageBitmap(bmp)
                                                customIconLoaded = true
                                            }
                                        }
                                    } catch(e: Exception){}
                                }
                                if (!customIconLoaded) {
                                    try {
                                        val uriStr = item.uri
                                        val pkg = android.content.Intent.parseUri(uriStr, android.content.Intent.URI_INTENT_SCHEME).`package` ?: android.content.Intent.parseUri(uriStr, android.content.Intent.URI_INTENT_SCHEME).component?.packageName ?: ""
                                        val loaded = manager.loadIcon(pkg)
                                        if (loaded != null && holder.iconView.tag == id) {
                                            holder.iconView.setImageBitmap(loaded)
                                        }
                                    } catch (e: Exception) {}
                                }
                            }
                        }
                    }
                }
            }

            holder.itemView.setOnClickListener {
                if (id.startsWith("folder:")) {
                    val uuid = id.removePrefix("folder:").substringBefore(":")
                    val intent = Intent(this@SidebarEditActivity, SidebarEditActivity::class.java).apply {
                        putExtra("FOLDER_UUID", uuid)
                        putExtra("FOLDER_FULL_ID", id)
                        putExtra("PAGE_ID", pageId)
                        val hId = this@SidebarEditActivity.intent.getStringExtra("HANDLE_ID")
                            ?: this@SidebarEditActivity.intent.getStringExtra("CONTAINER_ID") ?: "sidebar"
                        putExtra("HANDLE_ID", hId)
                        putExtra("CONTAINER_ID", hId)
                        putExtra("FOLDER_ICON_DEFER_TO_PARENT", true)
                    }
                    startActivityForResult(intent, 200)
                }
            }
            holder.dragHandle.setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN
                        && holder.bindingAdapterPosition != RecyclerView.NO_POSITION) {
                    itemTouchHelper.startDrag(holder)
                }
                false
            }
            holder.btnRemove.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val removedId = localIds.removeAt(pos)
                    notifyItemRemoved(pos)
                    if (folderUuid == null) saveIds()
                    com.example.feature.floating.trigger.FloatingTriggerRemovalClient
                        .removeForElement(this@SidebarEditActivity, removedId)
                    if (folderUuid != null) {
                        com.example.core.LogKeeper.writeLog("FolderElement", "child count after adding/removing: ${localIds.size}")
                    }
                }
            }
        }

        override fun getItemCount(): Int = localIds.size
    }
}
