package com.obddoctor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView

/**
 * حماية نافذة حوار من التراكب (Tapjacking).
 *
 * `filterTouchesWhenObscured` على نافذة النشاط لا تشمل نوافذ الحوار: لكل حوار نافذته المستقلة.
 * تُستدعى داخل محتوى الحوار فتُفعّل الحماية على جذر نافذته، فتُتجاهل اللمسات إذا غطّاها تطبيق آخر.
 * مهمة خصوصاً للحوارات التي تؤكد إجراءً خطراً (تثبيت تحديث، استبدال كل البيانات).
 */
@Composable
fun ProtectFromOverlays() {
    val view = LocalView.current
    SideEffect { view.rootView.filterTouchesWhenObscured = true }
}
