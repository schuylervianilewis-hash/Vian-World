/*
 * This file is from NetGuard.
 *
 * NetGuard is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Copyright © 2015–2020 Marcel Bokhorst (M66B)
 * Copyright © 2019–2026 Konrad Kollnig
 */

package eu.faircode.netguard;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;

import net.kollnig.missioncontrol.R;

public class ActivitySettings extends SettingsHostActivity {
    private static final String TAG = "ActivitySettings";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.AppThemeRed_NoActionBar);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            androidx.appcompat.app.ActionBar actionBar = getSupportActionBar();
            if (actionBar != null) {
                actionBar.setDisplayHomeAsUpEnabled(true);
            } else {
                Log.w(TAG, "Support ActionBar unavailable; wiring the MaterialToolbar navigation directly");
            }
            toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
            toolbar.setNavigationContentDescription("Back");
            toolbar.setNavigationOnClickListener(v -> finishSettingsFromToolbar());
        } else {
            Log.e(TAG, "Settings toolbar is missing; system Back remains available");
        }

        View appBar = findViewById(R.id.appbar);
        View appBarInsetTarget = resolveAppBarInsetTarget(appBar, toolbar);
        if (appBar == null) {
            Log.w(TAG, "Settings AppBar id missing; using the toolbar's parent as the inset target");
        }
        if (appBarInsetTarget != null) {
            final int appBarInitialTop = appBarInsetTarget.getPaddingTop();
            ViewCompat.setOnApplyWindowInsetsListener(appBarInsetTarget, (v, insets) -> {
                Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(v.getPaddingLeft(), appBarInitialTop + sysBars.top, v.getPaddingRight(), v.getPaddingBottom());
                return insets;
            });
        } else {
            Log.e(TAG, "Settings toolbar and AppBar are missing; top system-bar inset could not be applied");
        }

        View settingsContainer = findViewById(R.id.settings_container);
        if (settingsContainer == null) {
            View content = findViewById(android.R.id.content);
            ViewGroup layoutRoot = content instanceof ViewGroup ? (ViewGroup) content : null;
            if (layoutRoot != null && layoutRoot.getChildCount() == 1 &&
                    layoutRoot.getChildAt(0) instanceof ViewGroup) {
                layoutRoot = (ViewGroup) layoutRoot.getChildAt(0);
            }
            if (layoutRoot != null) {
                settingsContainer = createSettingsContainerFallback(this, layoutRoot);
                Log.e(TAG, "activity_settings is missing settings_container; installed a compatible fragment host fallback");
            } else {
                throw new IllegalStateException("Shield Settings layout has no usable content root for settings_container");
            }
        }
        final int containerInitialBottom = settingsContainer.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(settingsContainer, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), containerInitialBottom + sysBars.bottom);
            return insets;
        });

        initializeSettingsHost(R.id.settings_container, savedInstanceState);
    }

    void finishSettingsFromToolbar() {
        finish();
    }

    static View createSettingsContainerFallback(android.content.Context context, ViewGroup parent) {
        FrameLayout container = new FrameLayout(context);
        container.setId(R.id.settings_container);
        if (parent instanceof CoordinatorLayout) {
            CoordinatorLayout.LayoutParams params = new CoordinatorLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            params.setBehavior(new AppBarLayout.ScrollingViewBehavior());
            parent.addView(container, params);
        } else {
            parent.addView(container, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return container;
    }

    static View resolveAppBarInsetTarget(View appBar, MaterialToolbar toolbar) {
        if (appBar != null) {
            return appBar;
        }
        if (toolbar != null && toolbar.getParent() instanceof AppBarLayout) {
            return (View) toolbar.getParent();
        }
        return toolbar;
    }
}
