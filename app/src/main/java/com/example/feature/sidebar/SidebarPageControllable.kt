package com.example.feature.sidebar

interface SidebarPageControllable {
    fun onBackPressed(): Boolean = false
    fun hasDismissibleTransientUi(): Boolean = false
    fun dismissTransientUi() { onBackPressed() }
    fun onEditClicked() {}
    fun onPageSelected() {}
    fun onPageUnselected() {}
    fun onTrimMemory(level: Int) {}
    fun onPageScrollStateChanged(state: Int) {}
}
