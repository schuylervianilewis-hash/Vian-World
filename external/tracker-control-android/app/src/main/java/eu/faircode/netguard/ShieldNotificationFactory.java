/*
 * This file is part of the integrated TrackerControl / Shield module.
 *
 * It is free software: you can redistribute it and/or modify it under the
 * terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 */
package eu.faircode.netguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;
import androidx.preference.PreferenceManager;

import net.kollnig.missioncontrol.R;

/** Shared notification presentation for Sidebar HandleService and the VPN foreground service. */
public final class ShieldNotificationFactory {
    public static final int NOTIFICATION_ID = 1001;
    public static final String CHANNEL_ID = "vian_core_service_channel";
    private static final String STATE_PREFS = "sidebar_shield_notification_state";
    private static final String KEY_HANDLE_ACTIVE = "handle_service_active";
    private static final String KEY_SPEED_ENABLED = "speed_monitor_enabled";
    private static final String KEY_ICON = "small_icon";
    private static final String KEY_TITLE = "title";
    private static final String KEY_CONTENT = "content";
    private static final String READER_TTS_PREFS = "reader_tts_notification_state";
    private static final String KEY_TTS_ACTIVE = "active";
    private static final String KEY_TTS_PLAYING = "playing";
    private static final String KEY_TTS_BOOK = "book_title";
    private static final String KEY_TTS_CHAPTER = "chapter_title";
    private static boolean processInitialized;

    private ShieldNotificationFactory() {}

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Sidebar and Shield", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps Sidebar controls and Shield protection available.");
            channel.setShowBadge(false);
            channel.enableVibration(false);
            channel.enableLights(false);
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    public static void setHandleServiceActive(Context context, boolean active) {
        state(context).edit().putBoolean(KEY_HANDLE_ACTIVE, active).apply();
    }

    public static boolean isHandleServiceActive(Context context) {
        return state(context).getBoolean(KEY_HANDLE_ACTIVE, false);
    }

    public static Notification buildSidebarNotification(Context context, int icon, String title, String content, boolean speedEnabled) {
        state(context).edit().putBoolean(KEY_HANDLE_ACTIVE, true).putBoolean(KEY_SPEED_ENABLED, speedEnabled)
                .putInt(KEY_ICON, icon).putString(KEY_TITLE, title).putString(KEY_CONTENT, content).apply();
        return build(context, icon, title, content, speedEnabled);
    }

    public static Notification buildCurrentNotification(Context context, int fallbackIcon, String fallbackTitle, String fallbackContent) {
        SharedPreferences prefs = state(context);
        if (prefs.getBoolean(KEY_HANDLE_ACTIVE, false)) {
            return build(context, prefs.getInt(KEY_ICON, fallbackIcon), prefs.getString(KEY_TITLE, fallbackTitle),
                    prefs.getString(KEY_CONTENT, fallbackContent), prefs.getBoolean(KEY_SPEED_ENABLED, false));
        }
        return build(context, fallbackIcon, fallbackTitle, fallbackContent, false);
    }

    /**
     * TTS runs in :heavy. These methods deliberately read the shared preference file directly
     * instead of calling state(), whose first-call initialization resets the main-process
     * HandleService flag. commit() makes the playback state visible to the other process promptly.
     */
    public static void setReaderTtsState(Context context, boolean active, boolean playing,
                                         String bookTitle, String chapterTitle) {
        context.getSharedPreferences(READER_TTS_PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_TTS_ACTIVE, active)
                .putBoolean(KEY_TTS_PLAYING, playing)
                .putString(KEY_TTS_BOOK, bookTitle == null ? "" : bookTitle)
                .putString(KEY_TTS_CHAPTER, chapterTitle == null ? "" : chapterTitle)
                .commit();
    }

    public static boolean isReaderTtsActive(Context context) {
        return context.getSharedPreferences(READER_TTS_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_TTS_ACTIVE, false);
    }

    public static boolean hasSharedNotificationOwner(Context context) {
        SharedPreferences sidebar = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        SharedPreferences shield = PreferenceManager.getDefaultSharedPreferences(context);
        return sidebar.getBoolean(KEY_HANDLE_ACTIVE, false)
                || shield.getBoolean("enabled", false)
                || shield.getBoolean("show_stats", false);
    }

    /** Builds the one shared notification from raw cross-process state without resetting it. */
    public static Notification buildReaderTtsNotification(Context context) {
        SharedPreferences sidebar = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        if (sidebar.getBoolean(KEY_HANDLE_ACTIVE, false)) {
            return build(context, sidebar.getInt(KEY_ICON, R.drawable.ic_rocket_white),
                    sidebar.getString(KEY_TITLE, "Handles Active"),
                    sidebar.getString(KEY_CONTENT, "Listening for edge gestures"),
                    sidebar.getBoolean(KEY_SPEED_ENABLED, false));
        }
        SharedPreferences shield = PreferenceManager.getDefaultSharedPreferences(context);
        boolean enabled = shield.getBoolean("enabled", false);
        boolean showStats = shield.getBoolean("show_stats", false);
        if (enabled || showStats) {
            return build(context,
                    enabled ? R.drawable.ic_shield_check : R.drawable.ic_shield_plain_white,
                    enabled ? "Shield enabled" : "Shield off",
                    enabled ? "Tap to open Shield and check protection status" : "Protection is off • Tap to open Shield",
                    false);
        }
        SharedPreferences tts = context.getSharedPreferences(READER_TTS_PREFS, Context.MODE_PRIVATE);
        String book = tts.getString(KEY_TTS_BOOK, "Reader");
        return build(context, R.drawable.ic_rocket_white,
                (book == null || book.isEmpty()) ? "Reader" : book,
                "Reader audio playback", false);
    }

    /** Restores the non-TTS shared notification after TTS releases its foreground ownership. */
    public static Notification buildCurrentSharedNotification(Context context, int fallbackIcon,
                                                               String fallbackTitle, String fallbackContent) {
        SharedPreferences sidebar = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        if (sidebar.getBoolean(KEY_HANDLE_ACTIVE, false)) {
            return build(context, sidebar.getInt(KEY_ICON, fallbackIcon),
                    sidebar.getString(KEY_TITLE, fallbackTitle),
                    sidebar.getString(KEY_CONTENT, fallbackContent),
                    sidebar.getBoolean(KEY_SPEED_ENABLED, false));
        }
        SharedPreferences shield = PreferenceManager.getDefaultSharedPreferences(context);
        boolean enabled = shield.getBoolean("enabled", false);
        boolean showStats = shield.getBoolean("show_stats", false);
        if (enabled || showStats) {
            return build(context,
                    enabled ? R.drawable.ic_shield_check : R.drawable.ic_shield_plain_white,
                    enabled ? "Shield enabled" : "Shield off",
                    enabled ? "Tap to open Shield and check protection status" : "Protection is off • Tap to open Shield",
                    false);
        }
        return build(context, fallbackIcon, fallbackTitle, fallbackContent, false);
    }

    public static Notification buildShieldOnlyNotification(Context context, boolean enabled) {
        return build(context, enabled ? R.drawable.ic_shield_check : R.drawable.ic_shield_plain_white, enabled ? "Shield enabled" : "Shield off",
                enabled ? "Tap to open Shield and check protection status" : "Protection is off • Tap to open Shield", false);
    }

    /**
     * Keep the VPN foreground notification truthful when WireGuard is required
     * but its egress could not be started. If Sidebar owns the shared
     * presentation, retain its title/icon and append the protection gap.
     */
    public static Notification buildWireGuardUnavailableNotification(Context context, String detail) {
        SharedPreferences prefs = state(context);
        String suffix = "WireGuard unavailable — internet traffic is blocked while recovery is pending";
        if (!android.text.TextUtils.isEmpty(detail))
            suffix += ": " + detail;
        if (prefs.getBoolean(KEY_HANDLE_ACTIVE, false)) {
            String content = prefs.getString(KEY_CONTENT, "");
            return build(context, prefs.getInt(KEY_ICON, R.drawable.ic_shield_off),
                    prefs.getString(KEY_TITLE, "Sidebar active"),
                    (content == null || content.isEmpty() ? "" : content + " • ") + suffix,
                    prefs.getBoolean(KEY_SPEED_ENABLED, false));
        }
        return build(context, R.drawable.ic_shield_off, "Shield protection limited", suffix, false);
    }

    private static synchronized SharedPreferences state(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        // The active-service flag is process-local state. Clear a stale value left
        // behind if Android killed the process without calling Service.onDestroy().
        if (!processInitialized) {
            prefs.edit().putBoolean(KEY_HANDLE_ACTIVE, false).apply();
            processInitialized = true;
        }
        return prefs;
    }

    private static Notification build(Context context, int icon, String title, String content, boolean speedEnabled) {
        createNotificationChannel(context);
        PendingIntent open = PendingIntent.getActivity(context, 1201, ShieldControl.createOpenShieldIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent pauseIntent = new Intent(WidgetAdmin.INTENT_PAUSE);
        pauseIntent.setPackage(context.getPackageName());
        PendingIntent pause = PendingIntent.getBroadcast(context, 1202, pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String pauseLabel = getPauseLabel(context);
        String readerStatus = getReaderTtsStatus(context);
        RemoteViews expanded = new RemoteViews(context.getPackageName(), R.layout.notification_shield_expanded);
        bindContent(expanded, title, content, speedEnabled, readerStatus);
        bindActions(expanded, pauseLabel, pause, open, speedEnabled);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(icon > 0 ? icon : R.drawable.ic_rocket_white)
                .setContentTitle(title).setContentText(content).setContentIntent(open)
                .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
                .setCustomBigContentView(expanded)
                // Colorized tint is honored for eligible ongoing foreground notifications;
                // explicit RemoteViews colors keep the content theme-independent on all versions.
                .setColor(Color.rgb(48, 48, 48)).setColorized(speedEnabled);

        RemoteViews compact = new RemoteViews(context.getPackageName(), R.layout.notification_shield_compact);
        bindContent(compact, title, content, speedEnabled, readerStatus);
        if (speedEnabled) {
            // The folded speed-monitor row is for live throughput only. Actions remain
            // available in the expanded presentation where they do not replace the data.
            compact.setViewVisibility(R.id.actionPause, View.GONE);
            compact.setViewVisibility(R.id.actionOpen, View.GONE);
        } else {
            // Shield-only notifications retain their compact actions when speed monitoring is off.
            bindActions(compact, pauseLabel, pause, open, false);
        }
        builder.setCustomContentView(compact);
        return builder.build();
    }

    private static String getReaderTtsStatus(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(READER_TTS_PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_TTS_ACTIVE, false)) return "";
        String book = prefs.getString(KEY_TTS_BOOK, "");
        String chapter = prefs.getString(KEY_TTS_CHAPTER, "");
        String state = prefs.getBoolean(KEY_TTS_PLAYING, false) ? "Reading aloud" : "Paused";
        StringBuilder status = new StringBuilder(state);
        if (book != null && !book.isEmpty()) status.append(" · ").append(book);
        if (chapter != null && !chapter.isEmpty()) status.append(" — ").append(chapter);
        return status.toString();
    }

    private static void bindContent(RemoteViews views, String title, String content,
                                    boolean speedEnabled, String readerStatus) {
        views.setTextViewText(R.id.notificationTitle, title);
        views.setTextViewText(R.id.notificationContent, content);
        views.setTextViewText(R.id.notificationReaderStatus, readerStatus);
        views.setViewVisibility(R.id.notificationReaderStatus,
                android.text.TextUtils.isEmpty(readerStatus) ? View.GONE : View.VISIBLE);
        if (speedEnabled) {
            views.setInt(R.id.notificationRoot, "setBackgroundResource", R.drawable.bg_notification_speed_dark);
            views.setTextColor(R.id.notificationTitle, Color.WHITE);
            views.setTextColor(R.id.notificationContent, Color.rgb(224, 224, 224));
        }
    }

    private static void bindActions(RemoteViews views, String pauseLabel, PendingIntent pause, PendingIntent open, boolean speedEnabled) {
        views.setViewVisibility(R.id.actionPause, View.VISIBLE);
        views.setViewVisibility(R.id.actionOpen, View.VISIBLE);
        if (speedEnabled) {
            views.setTextColor(R.id.actionPause, Color.WHITE);
            views.setTextColor(R.id.actionOpen, Color.WHITE);
        }
        views.setTextViewText(R.id.actionPause, pauseLabel);
        views.setTextViewText(R.id.actionOpen, "Open Shield");
        views.setContentDescription(R.id.actionPause, pauseLabel);
        views.setContentDescription(R.id.actionOpen, "Open Shield");
        views.setOnClickPendingIntent(R.id.actionPause, pause);
        views.setOnClickPendingIntent(R.id.actionOpen, open);
    }

    private static String getPauseLabel(Context context) {
        String raw = PreferenceManager.getDefaultSharedPreferences(context).getString("pause", "10");
        int minutes;
        try { minutes = Integer.parseInt(raw); } catch (Exception ignored) { minutes = 10; }
        return minutes > 0 ? "Pause all (" + minutes + "m)" : "Pause all";
    }
}
