package com.reportfit.agent.collect

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** 접근성 노드 트리에서 '지금 화면에 보이는 글자'와 대화 목록(스크롤 영역)을 꺼낸다. */
object ScreenReader {
    data class Snapshot(val boxes: List<TextBox>, val list: AccessibilityNodeInfo?, val listBounds: Rect?) {
        /** 화면이 다 바뀌었는지 비교할 때 쓰는 요약 */
        val signature get() = boxes.joinToString("\u0001") { "${it.text}@${it.top}" }
    }

    fun read(root: AccessibilityNodeInfo?): Snapshot {
        if (root == null) return Snapshot(emptyList(), null, null)
        val boxes = mutableListOf<TextBox>()
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        val r = Rect()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40 || !n.isVisibleToUser) return
            n.getBoundsInScreen(r)
            if (n.isScrollable && r.width() * r.height() > bestArea) {
                best = n; bestArea = r.width() * r.height()
            }
            val text = n.text?.toString() ?: n.contentDescription?.toString().takeIf { n.childCount == 0 }
            if (!text.isNullOrBlank() && !n.isEditable && r.width() > 0 && r.height() > 0) {
                boxes += TextBox(text, r.left, r.top, r.right, r.bottom)
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        val bounds = best?.let { Rect().also(it::getBoundsInScreen) }
        return Snapshot(boxes, best, bounds)
    }
}
