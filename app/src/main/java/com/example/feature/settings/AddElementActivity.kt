package com.example.feature.settings

import com.example.feature.element.AddElementCapabilityPolicy
import com.example.feature.element.shouldReopenAddElementChildPicker
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import org.json.JSONObject
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.room.Room


private const val REQUEST_NEW_FOLDER_EDITOR = AddElementRequestCodes.NEW_FOLDER_EDITOR

class AddElementActivity : ComponentActivity() {
    private val folderSessionElementIds = arrayListOf<String>()
    private var lastChildPickerIntent: Intent? = null
    private var lastChildPickerRequestCode: Int? = null
    private var folderSessionTitleView: TextView? = null

    private fun isMultiAddSession(): Boolean =
        intent.getBooleanExtra("MULTI_ADD_SESSION", false) ||
            intent.getBooleanExtra("FOLDER_MULTI_ADD_SESSION", false)

    private fun isFolderMultiAddSession(): Boolean =
        intent.getBooleanExtra("FOLDER_MULTI_ADD_SESSION", false) ||
            !intent.getStringExtra("FOLDER_UUID").isNullOrBlank()

    private fun isAppsGridMultiAddSession(): Boolean =
        isMultiAddSession() && !isFolderMultiAddSession()

    private fun refreshMultiAddSessionUi() {
        val count = folderSessionElementIds.size
        folderSessionTitleView?.text = if (count == 1) "Add element (1)" else "Add elements ($count)"
    }

    private fun finishMultiAddSession() {
        if (folderSessionElementIds.isEmpty()) {
            setResult(Activity.RESULT_CANCELED)
        } else if (isAppsGridMultiAddSession()) {
            // Apps Grid selections have already been persisted one-by-one.
            setResult(Activity.RESULT_OK, Intent().putExtra("ELEMENTS_SAVED_DIRECTLY", true))
        } else {
            // Folder contents remain a batch: the folder editor owns their final save.
            setResult(Activity.RESULT_OK, Intent().putStringArrayListExtra("ELEMENT_IDS", ArrayList(folderSessionElementIds)))
        }
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList("FOLDER_SESSION_ELEMENT_IDS", ArrayList(folderSessionElementIds))
        lastChildPickerIntent?.let { outState.putParcelable("LAST_CHILD_PICKER_INTENT", it) }
        lastChildPickerRequestCode?.let { outState.putInt("LAST_CHILD_PICKER_REQUEST_CODE", it) }
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val multiAddSession = isMultiAddSession()
        @Suppress("DEPRECATION")
        lastChildPickerIntent = savedInstanceState?.getParcelable<Intent>("LAST_CHILD_PICKER_INTENT")
        lastChildPickerRequestCode = savedInstanceState
            ?.getInt("LAST_CHILD_PICKER_REQUEST_CODE", -1)
            ?.takeIf { it >= 0 }

        if (multiAddSession) {
            savedInstanceState?.getStringArrayList("FOLDER_SESSION_ELEMENT_IDS")?.let(folderSessionElementIds::addAll)
            onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = finishMultiAddSession()
            })
        }

        val density = resources.displayMetrics.density
        
        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.parseColor("#121212"))
        }
        
        // Toolbar
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (56 * density).toInt())
            setBackgroundColor(Color.parseColor("#1DB954")) // A green-ish or teal color
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
        }
        
        val backIcon = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_revert) // Use revert as back
            setColorFilter(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()).apply { marginEnd = (16 * density).toInt() }
            setOnClickListener {
                if (multiAddSession) finishMultiAddSession() else finish()
            }
        }
        
        val titleView = TextView(this).apply {
            text = "Add element"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        folderSessionTitleView = titleView
        // Multi-add is ended with Back. Selections persist immediately for grid targets;
        // Folder selections are returned as one pending batch when the user leaves this flow.
        toolbar.addView(backIcon)
        toolbar.addView(titleView)
        mainLayout.addView(toolbar)
        
        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        
        val contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        
        fun addHeader(text: String) {
            val header = TextView(this).apply {
                this.text = text
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setBackgroundColor(Color.parseColor("#333333"))
                setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            contentLayout.addView(header)
        }
        
        fun addItem(iconRes: Int, text: String, enabled: Boolean = true, tintIcon: Boolean = true, onClick: () -> Unit) {
            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
                isClickable = enabled
                isFocusable = enabled
                alpha = if (enabled) 1f else 0.42f
                val outValue = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
                if (enabled) setOnClickListener { onClick() }
            }
            
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                if (tintIcon) setColorFilter(Color.WHITE)
                alpha = if (enabled) 1f else 0.42f
                layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()).apply { marginEnd = (16 * density).toInt() }
            }
            
            val label = TextView(this).apply {
                this.text = text
                setTextColor(Color.WHITE)
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                alpha = if (enabled) 1f else 0.42f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            
            itemLayout.addView(icon)
            itemLayout.addView(label)
            contentLayout.addView(itemLayout)
            
            // Divider
            val divider = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(Color.parseColor("#222222"))
            }
            contentLayout.addView(divider)
        }
        
        val pageId = intent.getStringExtra("PAGE_ID")
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: "sidebar"
        val isHybridGrid = intent.getBooleanExtra("IS_HYBRID_GRID", false)
        val isFloatingTrigger = intent.getBooleanExtra("IS_FLOATING_TRIGGER_SELECTION", false)
        val isHandleGestureSelection = intent.getBooleanExtra("IS_HANDLE_GESTURE_SELECTION", false)
        val pageType = intent.getStringExtra("PAGE_TYPE")
        val capabilities = AddElementCapabilityPolicy.resolve(
            isLauncherHomePicker = intent.getBooleanExtra("SIDEBAR_HOME_PICKER", false),
            isFloatingTriggerSelection = isFloatingTrigger,
            isHandleGestureSelection = isHandleGestureSelection,
            isFolderDestination = isFolderMultiAddSession(),
            isHybridGrid = isHybridGrid
        )

        com.example.core.LogKeeper.log(
            this,
            "MiniAppLaunchRouting",
            "ROUTING_DIAG: ADD_ELEMENT_ACTIVITY_CREATED pageId=$pageId containerId=$containerId isHybrid=$isHybridGrid pageType=$pageType isFloatingTriggerSelection=$isFloatingTrigger isHandleGestureSelection=$isHandleGestureSelection"
        )

        addHeader("Default actions")
        addItem(android.R.drawable.ic_menu_agenda, "App") {
            val appIntent = Intent(this, AppPickerActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(appIntent, 200)
        }
        addItem(android.R.drawable.ic_menu_share, "Shortcut") {
            val sIntent = Intent(this, ShortcutPickerActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(sIntent, 300)
        }
        addItem(android.R.drawable.ic_menu_manage, "Intent") {
            val iIntent = Intent(this, IntentPickerActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(iIntent, 301)
        }
        if (capabilities.showFullSizeWidget) {
            addItem(android.R.drawable.ic_menu_gallery, "Widget") {
                if (intent.getBooleanExtra("SIDEBAR_HOME_PICKER", false)) {
                    // Home widgets belong to the launcher's AppWidgetHost, not Sidebar's host.
                    setResult(
                        Activity.RESULT_OK,
                        Intent().putExtra("OPEN_LAUNCHER_WIDGET_PICKER", true)
                    )
                    finish()
                } else {
                    val pickerIntent = Intent(this, com.example.WidgetPickerActivity::class.java).apply {
                        putExtra("ACTION_TYPE", "RETURN_ID")
                        putExtra("PAGE_ID", pageId)
                        putExtra("CONTAINER_ID", containerId)
                        putExtra("IS_HYBRID_GRID", isHybridGrid)
                        putExtra("PAGE_TYPE", pageType)
                    }
                    launchChildPicker(pickerIntent, 400)
                }
            }
        }

        if (capabilities.showPopupWidget) {
            addItem(android.R.drawable.ic_menu_gallery, "Popup Widget") {
                val pickerIntent = Intent(this, com.example.WidgetPickerActivity::class.java).apply {
                    putExtra("ACTION_TYPE", "RETURN_ID")
                    putExtra("PAGE_ID", pageId)
                    putExtra("CONTAINER_ID", containerId)
                    putExtra("IS_HYBRID_GRID", isHybridGrid)
                    putExtra("PAGE_TYPE", pageType)
                }
                launchChildPicker(pickerIntent, 500)
            }
        }

        fun openActionPicker(category: String, title: String) {
            val pickerIntent = Intent(this, ActionPickerActivity::class.java).apply {
                putExtra("CATEGORY", category)
                putExtra("TITLE", title)
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(pickerIntent, 500)
        }

        addHeader("Special items")
        if (com.example.feature.element.shouldShowPrivacySecurityPicker(isFloatingTrigger)) {
            addItem(android.R.drawable.ic_lock_lock, "Privacy & Security") {
                launchChildPicker(
                    Intent(this, PrivacySecurityPickerActivity::class.java),
                    AddElementRequestCodes.PRIVACY_SECURITY_PICKER
                )
            }
        }

        if (capabilities.showFolder) {
            addItem(android.R.drawable.ic_menu_more, "Folder") {
                if (intent.getBooleanExtra("SIDEBAR_HOME_PICKER", false)) {
                    // This picker is hosted by the launcher. Ask it to create its native
                    // launcher folder so folder contents, gestures and appearance remain
                    // managed by the launcher's own folder implementation.
                    setResult(
                        Activity.RESULT_OK,
                        Intent().putExtra("CREATE_LAUNCHER_FOLDER", true)
                    )
                    finish()
                } else {
                    val options = arrayOf("Grid", "Stack")
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Folder style")
                        .setItems(options) { _, which ->
                            val input = android.widget.EditText(this)
                            input.hint = "Folder Name"
                            input.setText("New Folder")
                            android.app.AlertDialog.Builder(this)
                                .setTitle("Folder Name")
                                .setView(input)
                                .setPositiveButton("OK") { _, _ ->
                                    val folderName = input.text.toString().takeIf { it.isNotEmpty() } ?: "New Folder"
                                    val uuid = java.util.UUID.randomUUID().toString()
                                    val folderJson = JSONObject().apply {
                                        put("name", folderName)
                                        put("colorHex", "#444444")
                                        put("items", org.json.JSONArray())
                                        put("folderStyle", which)
                                        put("popupColumns", 3)
                                        put("popupRows", 3)
                                    }
                                    val folderId = "folder:$uuid:${folderJson.toString()}"
                                    launchNewFolderEditor(folderId)
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }
                        .show()
                }
            }
        }
        if (capabilities.showFloatingTrigger) {
            addItem(android.R.drawable.ic_menu_crop, "Floating Trigger") {
                showFloatingTriggerAssociationDialog(pageId, containerId, isHybridGrid, pageType)
            }
        }
        addItem(com.example.R.drawable.ic_language, "Link") {
            val linkIntent = Intent(this, LinkPickerActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(linkIntent, 302)
        }
        addItem(com.example.R.drawable.ic_language, "Offline PWA") {
            val pwaIntent = Intent(this, com.example.feature.pwa.PwaListActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
                putExtra("IS_PICKING", true)
            }
            launchChildPicker(pwaIntent, 600)
        }

        if (capabilities.showQuickCalls) {
            addItem(android.R.drawable.sym_action_call, "Quick Calls") {
                val quickCallIntent = Intent(this, com.example.feature.quickcall.QuickCallPickerActivity::class.java).apply {
                    putExtra("PAGE_ID", pageId)
                    putExtra("CONTAINER_ID", containerId)
                    putExtra("IS_HYBRID_GRID", isHybridGrid && !isFloatingTrigger && !isHandleGestureSelection)
                    putExtra("PAGE_TYPE", pageType)
                }
                launchChildPicker(quickCallIntent, 303)
            }
        }
        
        addItem(android.R.drawable.ic_menu_agenda, "Utilities") { openActionPicker("utilities", "Utilities") }
        addItem(android.R.drawable.ic_menu_view, "Floating Window Mini-Apps") {
            val miniAppsIntent = Intent(this, FloatingWindowMiniAppsPickerActivity::class.java).apply {
                putExtra("PAGE_ID", pageId)
                putExtra("CONTAINER_ID", containerId)
                putExtra("IS_HYBRID_GRID", isHybridGrid)
                putExtra("PAGE_TYPE", pageType)
            }
            launchChildPicker(miniAppsIntent, 900)
        }

        addHeader("Android actions")
        addItem(android.R.drawable.ic_menu_camera, "Record") { openActionPicker("screen_capture", "Record") }
        addItem(android.R.drawable.ic_menu_manage, "System Quick Tiles") { openActionPicker("quick_tiles", "Quick Tiles") }
        addItem(android.R.drawable.ic_menu_preferences, "Android Settings Shortcut") { openActionPicker("settings_shortcut", "Settings Shortcut") }
        addItem(android.R.drawable.ic_menu_info_details, "System") { openActionPicker("system", "System Actions") }
        addItem(android.R.drawable.ic_lock_silent_mode, "Volume") { openActionPicker("volume", "Volume Actions") }
        addItem(android.R.drawable.ic_media_play, "Media") { openActionPicker("media", "Media Actions") }
        addItem(android.R.drawable.ic_menu_view, "Display") { openActionPicker("display", "Display Actions") }
        
        scrollView.addView(contentLayout)
        mainLayout.addView(scrollView)
        
        setContentView(mainLayout)
        if (multiAddSession) refreshMultiAddSessionUi()

    }

    private fun launchChildPicker(pickerIntent: Intent, requestCode: Int) {
        val coordinatedIntent = Intent(pickerIntent).putExtra("ADD_ELEMENT_COORDINATED", true)
        lastChildPickerIntent = Intent(coordinatedIntent)
        lastChildPickerRequestCode = requestCode
        startActivityForResult(coordinatedIntent, requestCode)
    }

    private fun reopenChildPickerIfNeeded(requestCode: Int) {
        if (!shouldReopenAddElementChildPicker(
                isMultiAddSession(),
                intent.getBooleanExtra("IS_HYBRID_GRID", false),
                requestCode,
                isLauncherHomePicker = intent.getBooleanExtra("SIDEBAR_HOME_PICKER", false),
                isFloatingTriggerSelection = intent.getBooleanExtra("IS_FLOATING_TRIGGER_SELECTION", false),
                isHandleGestureSelection = intent.getBooleanExtra("IS_HANDLE_GESTURE_SELECTION", false)
            )
        ) return
        val pickerIntent = lastChildPickerIntent ?: return
        if (lastChildPickerRequestCode != requestCode) return
        // Relaunch before drawing the root picker again; the same child page remains the
        // user's active context after each successful multi-add selection.
        startActivityForResult(Intent(pickerIntent), requestCode)
    }

    private fun handleElementSelected(id: String, displayName: String? = null) {
        val pageId = intent.getStringExtra("PAGE_ID")
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: "sidebar"
        val isFloatingTriggerSelection = intent.getBooleanExtra("IS_FLOATING_TRIGGER_SELECTION", false)
        val isHandleGestureSelection = intent.getBooleanExtra("IS_HANDLE_GESTURE_SELECTION", false)
        val isDirectElementSelection = isFloatingTriggerSelection || isHandleGestureSelection
        val isHybridGrid = intent.getBooleanExtra("IS_HYBRID_GRID", false) && !isDirectElementSelection
        if (isDirectElementSelection) {
            // Target validation and activation are performed in the Main process, where the
            // authoritative Sidebar model and FloatingTriggerManager live.
            finishWithId(id)
            return
        }
        com.example.core.LogKeeper.log(
            this,
            "MiniAppLaunchRouting",
            "ROUTING_DIAG: HANDLE_ELEMENT_SELECTED elementId=$id isHybrid=$isHybridGrid pageId=$pageId containerId=$containerId"
        )
        if (isHybridGrid && !pageId.isNullOrEmpty()) {
            val cols = if (id.startsWith("widget:") || id.startsWith("popup_widget:")) 2 else 1
            val rows = if (id.startsWith("widget:") || id.startsWith("popup_widget:")) 2 else 1
            val added = com.example.feature.element.ElementPlacementHelper.addElementToHybridGrid(
                this,
                pageId,
                id,
                cols = cols,
                rows = rows,
                containerId = containerId
            )
            if (!added) {
                android.widget.Toast.makeText(
                    this,
                    "Could not add: no available grid space or placement failed",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return
            }
            val name = displayName ?: when {
                id.startsWith("app:") -> id.removePrefix("app:")
                id.startsWith("pwa:") -> "Offline PWA"
                id.startsWith("link:") -> "Link"
                id.startsWith("quick_call:") -> displayName ?: "Quick Call"
                id.startsWith("system:") -> id.removePrefix("system:").replace("_", " ").replaceFirstChar { it.uppercase() }
                id.startsWith("widget:") -> "Widget"
                id.startsWith("popup_widget:") -> "Popup Widget"
                id.startsWith("folder:") -> "Folder"
                id.startsWith("spacer:") -> "Spacer"
                else -> "Element"
            }
            android.widget.Toast.makeText(this, "Added: $name", android.widget.Toast.LENGTH_SHORT).show()
        } else if (isAppsGridMultiAddSession()) {
            if (pageId.isNullOrBlank()) {
                android.widget.Toast.makeText(this, "Cannot add: Apps Grid page is missing", android.widget.Toast.LENGTH_LONG).show()
                return
            }
            val targetId = com.example.feature.element.ElementPlacementHelper.assignInstanceIfNote(id)
            if (targetId in folderSessionElementIds) {
                android.widget.Toast.makeText(this, "Already added", android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            val added = com.example.feature.element.ElementPlacementHelper.addElementToAppsGrid(
                this,
                pageId,
                targetId,
                containerId
            )
            if (added) {
                folderSessionElementIds.add(targetId)
                refreshMultiAddSessionUi()
                android.widget.Toast.makeText(this, "Added: ${displayName ?: "Element"}", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(this, "Could not add element. Try again.", android.widget.Toast.LENGTH_LONG).show()
            }
        } else if (isMultiAddSession() && !isHybridGrid) {
            // Folder additions remain pending until this Add Element flow closes and returns to the Folder editor.
            val targetId = com.example.feature.element.ElementPlacementHelper.assignInstanceIfNote(id)
            if (targetId !in folderSessionElementIds) {
                folderSessionElementIds.add(targetId)
                refreshMultiAddSessionUi()
                android.widget.Toast.makeText(this, "Selected: ${displayName ?: "Element"}", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(this, "Already selected", android.widget.Toast.LENGTH_SHORT).show()
            }
        } else {
            finishWithId(id, displayName)
        }
    }

    private fun finishWithId(id: String, displayName: String? = null) {
        val isDirectElementSelection =
            intent.getBooleanExtra("IS_FLOATING_TRIGGER_SELECTION", false) ||
                intent.getBooleanExtra("IS_HANDLE_GESTURE_SELECTION", false)
        val targetId = com.example.feature.element.ElementPlacementHelper.assignInstanceIfNote(id)
        val containerId = intent.getStringExtra("CONTAINER_ID")
        com.example.core.LogKeeper.log(
            this,
            "MiniAppLaunchRouting",
            "ROUTING_DIAG: FINISH_WITH_ELEMENT_ID elementId=$targetId containerId=$containerId"
        )
        val resultIntent = Intent().apply {
            putExtra("ELEMENT_ID", targetId)
            if (!displayName.isNullOrBlank()) {
                putExtra("DISPLAY_NAME", displayName)
            }
            if (containerId != null) {
                putExtra("CONTAINER_ID", containerId)
            }
        }
        setResult(Activity.RESULT_OK, resultIntent)

        if (!isDirectElementSelection) {
        val handleId = intent.getStringExtra("handle_id")
        val gesture = intent.getStringExtra("gesture")
        if (!handleId.isNullOrEmpty() && !gesture.isNullOrEmpty()) {
            com.example.core.HandleManager.getInstance(this).configureGesture(handleId, gesture, id)
        } else if (intent?.action == "SELECT_ELEMENT_FOR_HANDLE") {
            val prefix = intent.getStringExtra("handle_prefix") ?: ""
            val gest = intent.getStringExtra("gesture") ?: ""
            if (prefix.isNotEmpty() && gest.isNotEmpty()) {
                val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                prefs.edit().putString("${prefix}$gest", "open_element:$id").apply()
                
                // Notify service to reload configuration
                val updateIntent = Intent(this, com.example.core.HandleService::class.java).apply {
                    action = "UPDATE_CONFIG"
                }
                startService(updateIntent)
            }
        }
        }
        finish()
    }
    
    private fun launchNewFolderEditor(folderId: String) {
        val uuid = folderId.removePrefix("folder:").substringBefore(":")
        val containerId = intent.getStringExtra("CONTAINER_ID") ?: "sidebar"
        val editorIntent = Intent(this, com.example.SidebarEditActivity::class.java).apply {
            putExtra("FOLDER_UUID", uuid)
            putExtra("FOLDER_FULL_ID", folderId)
            putExtra("PAGE_ID", intent.getStringExtra("PAGE_ID") ?: "default_apps")
            putExtra("CONTAINER_ID", containerId)
            putExtra("HANDLE_ID", intent.getStringExtra("HANDLE_ID") ?: containerId)
            putExtra("PAGE_TYPE", intent.getStringExtra("PAGE_TYPE") ?: "apps")
            putExtra("IS_HYBRID_GRID", intent.getBooleanExtra("IS_HYBRID_GRID", false))
        }
        com.example.core.LogKeeper.writeLog(
            "FolderElement",
            "opened new Folder editor before parent placement; uuid=$uuid containerId=$containerId"
        )
        startActivityForResult(editorIntent, REQUEST_NEW_FOLDER_EDITOR)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_NEW_FOLDER_EDITOR) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                val updatedFolder = data.getStringExtra("UPDATED_FOLDER")
                val uuid = data.getStringExtra("FOLDER_UUID")
                if (!updatedFolder.isNullOrBlank() && !uuid.isNullOrBlank() &&
                    updatedFolder.startsWith("folder:" + uuid + ":")
                ) {
                    val folderName = runCatching {
                        JSONObject(updatedFolder.substringAfter("folder:" + uuid + ":"))
                            .optString("name", "Folder")
                    }.getOrDefault("Folder")
                    com.example.core.LogKeeper.writeLog(
                        "FolderElement",
                        "new Folder editor saved; uuid=$uuid; returning completed folder to original Add Element destination"
                    )
                    handleElementSelected(updatedFolder, folderName)
                } else {
                    com.example.core.LogKeeper.writeLog(
                        "FolderElement",
                        "new Folder editor returned invalid result; pending folder not placed"
                    )
                    android.widget.Toast.makeText(this, "Folder could not be saved", Toast.LENGTH_LONG).show()
                }
            } else {
                com.example.core.LogKeeper.writeLog(
                    "FolderElement",
                    "new Folder editor cancelled; pending folder discarded; parent unchanged"
                )
            }
            return
        }
        com.example.core.LogKeeper.writeLog("AddElementActivity", "onActivityResult req=$requestCode res=$resultCode data=$data")
        if (resultCode == Activity.RESULT_OK && data != null) {
            val id = data.getStringExtra("ELEMENT_ID")
            val displayName = data.getStringExtra("DISPLAY_NAME")
            if (id != null) {
                if (requestCode == 700) {
                    // Selecting a target only creates the Sidebar association. The button is
                    // activated later by tapping the Floating Trigger element itself.
                    handleElementSelected("floating_trigger:$id", displayName ?: "Trigger: $id")
                    return
                }
                val finalId = if (requestCode == 500 && id.startsWith("widget:")) "popup_widget:" + id.removePrefix("widget:") else id
                handleElementSelected(finalId, displayName)
                reopenChildPickerIfNeeded(requestCode)
            } else {
                com.example.core.LogKeeper.writeLog("AddElementActivity", "ELEMENT_ID was null in data!")
            }
        } else {
            // Did it fail? If they cancelled, we might just stay here. 
            // But if it was a failure in picking, they are stuck. 
            // Let's just finish the AddElementActivity if a picker is cancelled so they don't get stuck.
            if (requestCode == 300) { // ShortcutPickerActivity
                com.example.core.LogKeeper.writeLog("AddElementActivity", "ShortcutPicker cancelled or failed.")
            }
        }
    }

    private fun showFloatingTriggerAssociationDialog(
        pageId: String?,
        containerId: String,
        isHybridGrid: Boolean,
        pageType: String?
    ) {
        // The Add Element screen runs in :heavy; target discovery and activation belong to
        // Main's authoritative Sidebar/FloatingTrigger runtime. Use the normal picker here.
        launchFullFloatingTriggerPicker(pageId, containerId, pageType)
    }

    private fun launchFullFloatingTriggerPicker(
        pageId: String?,
        containerId: String,
        pageType: String?
    ) {
        val intent = Intent(this, AddElementActivity::class.java).apply {
            putExtra("IS_FLOATING_TRIGGER_SELECTION", true)
            putExtra("PAGE_ID", pageId)
            putExtra("CONTAINER_ID", containerId)
            putExtra("IS_HYBRID_GRID", false)
            putExtra("PAGE_TYPE", pageType)
        }
        startActivityForResult(intent, 700)
    }

    private fun showUnsupportedFloatingTriggerExplanation(reason: String) {
        com.example.core.LogKeeper.log(this, "FloatingTriggerPicker", "UNSUPPORTED_TARGET reason=$reason")
        if (!isFinishing && !isDestroyed) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Unsupported Floating Trigger Target")
                .setMessage(reason)
                .setPositiveButton("OK", null)
                .show()
        } else {
            android.widget.Toast.makeText(this, reason, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
