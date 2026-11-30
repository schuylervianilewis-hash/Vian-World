package com.example.feature.sidebar

interface SidebarPageControllable {
    fun onBackPressed(): Boolean = false
    fun onEditClicked() {}
    fun onPageSelected() {}
    fun onPageUnselected() {}
    fun onTrimMemory(level: Int) {}
    fun onPageScrollStateChanged(state: Int) {}
}
