package com.reportfit.agent.collect

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.reportfit.agent.MainActivity
import com.reportfit.agent.store.CaseStore
import com.reportfit.agent.store.ImageRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 채팅 화면 수집 서비스. res/xml/collector_service.xml 의 packageNames(당근·카카오톡)에서만 동작한다.
 * 사건이 진행 중이고 지원 앱이 앞에 있을 때만 오버레이 버튼을 보여 준다.
 * 사용자가 "○○한테 사기당했어요"라고 말해 사건을 시작하면 [runMission] 으로 에이전트가 그 대화만 찾아 모은다(AgentRunner).
 */
class CollectorService : AccessibilityService(), AgentHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val foreground = MutableStateFlow<String?>(null)
    private val stop = AtomicBoolean(false)
    private var overlay: Overlay? = null
    private var job: Job? = null
    private var watchJob: Job? = null
    /** 에이전트가 일하는 동안 오버레이 제목에 쓸 앱 이름 */
    private var missionLabel: String? = null
    /** 싹다정리로 돌아간 직후, 뒤늦게 오는 지원 앱 창 이벤트로 오버레이가 다시 뜨지 않게 이 시각까지 무시한다 */
    private var quietUntil = 0L
    private lateinit var store: CaseStore

    override val foregroundPackage: String? get() = foreground.value
    override val screenWidth: Int get() = resources.displayMetrics.widthPixels
    override val screenHeight: Int get() = resources.displayMetrics.heightPixels

    override fun onServiceConnected() {
        instance = this
        store = CaseStore.get(this)
        overlay = Overlay(this, object : Overlay.Actions {
            override fun collectFromHere() = start(single = false)
            override fun collectThisScreen() = start(single = true)
            override fun stop() = stop.set(true)
            override fun openApp() = openReview()
            override fun dismiss() = Collection.set(Collection.State.Idle).also { foreground.value = null }
        })
        scope.launch {
            combine(store.current, foreground, Collection.state) { case, pkg, state -> Triple(case, pkg, state) }
                .collect { (case, pkg, state) -> render(case != null, pkg, state) }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (android.os.SystemClock.uptimeMillis() < quietUntil) return
        if (AppProfile.of(pkg) != null) foreground.value = pkg
    }

    override fun onInterrupt() { stop.set(true) }

    override fun onDestroy() {
        instance = null
        overlay?.hide()
        scope.cancel()
        super.onDestroy()
    }

    private fun render(caseActive: Boolean, pkg: String?, state: Collection.State) {
        val ov = overlay ?: return
        val running = state is Collection.State.Running
        val profile = AppProfile.of(pkg)
        if (running || (caseActive && profile != null)) {
            ov.show(profile?.label ?: missionLabel ?: getString(com.reportfit.agent.R.string.overlay_agent_title), state, profile?.hasChat ?: true)
            watchForeground()
        } else {
            ov.hide()
        }
    }

    /**
     * 서비스는 지원 앱(packageNames)의 이벤트와 창만 받는다. 사용자가 홈이나 다른 앱으로 가면 앞 창을 읽을 수 없게 되므로,
     * 오버레이가 떠 있는 동안 1초마다 앞 창이 아직 지원 앱인지만 확인하고, 두 번 연속 아니면 숨긴다(화면 내용은 읽지 않는다).
     */
    private fun watchForeground() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            var misses = 0
            while (isActive && overlay?.isShowing == true) {
                delay(1000)
                if (overlay?.isShowing != true || android.os.SystemClock.uptimeMillis() < quietUntil) break
                if (Collection.state.value is Collection.State.Running) { misses = 0; continue }
                val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                if (pkg != null && AppProfile.of(pkg) != null) {
                    misses = 0
                    if (pkg != foreground.value) foreground.value = pkg
                } else if (++misses >= 2) {
                    foreground.value = null
                }
            }
        }
    }

    private fun start(single: Boolean) {
        if (job?.isActive == true) return
        val profile = AppProfile.of(foreground.value) ?: return
        stop.set(false)
        job = scope.launch {
            val script = CollectionScript(this@CollectorService, store, profile) { stop.get() }
            runCatching { if (single) script.collectSingle() else script.collectScroll() }
                .onFailure { Collection.set(Collection.State.Failed(failMessage(it, "수집 중 문제가 생겼어요"))) }
        }
    }

    /** 말 한마디로 시작한 사건: 에이전트가 앱을 열고, 그 대화방을 찾아, 대화·게시글·프로필을 모은 뒤 싹다정리로 돌아와 분석을 건다. */
    fun runMission(target: AgentTarget) {
        if (job?.isActive == true) return
        stop.set(false)
        missionLabel = target.app.label
        job = scope.launch {
            val ok = runCatching { AgentRunner(this@CollectorService, store, target) { stop.get() }.run() }
                .onFailure { Collection.set(Collection.State.Failed(failMessage(it, "에이전트가 일하다 문제가 생겼어요"))) }
                .getOrDefault(false)
            missionLabel = null
            if (ok) {
                val chats = store.current.value?.items?.count { !it.excluded } ?: 0
                Collection.set(Collection.State.Done(0, 0, "에이전트가 자료 ${chats}개를 모았어요"))
                delay(900)
                openReview(MainActivity.ROUTE_AGENT_DONE)
            }
        }
    }

    private fun openReview(route: String = MainActivity.ROUTE_GUIDE) {
        quietUntil = android.os.SystemClock.uptimeMillis() + 2500
        watchJob?.cancel()
        foreground.value = null
        Collection.set(Collection.State.Idle)
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    // ---- AgentHost ----

    override fun launch(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        // 앱이 마지막으로 보던 화면이 아니라 첫 화면(채팅 목록)부터 열리게 한다
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return true
    }

    override suspend fun clickText(maxTop: Int?, touch: Boolean, match: (String) -> Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val r = android.graphics.Rect()
        var hit: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (hit != null || depth > 40 || !n.isVisibleToUser) return
            n.getBoundsInScreen(r)
            val text = n.text?.toString() ?: n.contentDescription?.toString()
            if (!text.isNullOrBlank() && (maxTop == null || r.top < maxTop) && match(text)) { hit = n; return }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        val node = hit ?: run {
            if (com.reportfit.agent.BuildConfig.DEBUG) {
                android.util.Log.d("ReportFit", "clickText miss in ${root.packageName}: " + ScreenReader.read(root).boxes.joinToString(" | ") { "${it.text}@${it.top}" }.take(1500))
            }
            return false
        }
        // 글자 자체가 눌리지 않으면 눌리는 부모(목록의 한 줄 등)를 누른다
        if (!touch) {
            var c: AccessibilityNodeInfo? = node
            while (c != null && !c.isClickable) c = c.parent
            if (c?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        }
        node.getBoundsInScreen(r)
        val tap = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        return dispatch(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(tap, 0, 60)).build())
    }

    override suspend fun clickTextOnScreen(match: (String) -> Boolean): Boolean {
        // 오버레이를 잠깐 숨기고 찍는다(오버레이 안내 문구에 상대 이름이 들어 있어 잘못 누를 수 있다)
        overlay?.setHiddenForCapture(true)
        delay(150)
        val bitmap = try { takeScreenshotBitmap() } finally { overlay?.setHiddenForCapture(false) } ?: return false
        val lines = try { ScreenOcr.lines(bitmap) } finally { bitmap.recycle() }
        if (com.reportfit.agent.BuildConfig.DEBUG) android.util.Log.d("ReportFit", "ocr: " + lines.joinToString(" | ") { "${it.first}@${it.second.top}" }.take(1500))
        // 위쪽 상태 표시줄·아래쪽 탭 줄은 빼고, 맞는 줄 중 가장 위의 것을 누른다
        val hit = lines.filter { (_, r) -> r.top > screenHeight / 20 && r.bottom < screenHeight * 0.88 }
            .firstOrNull { (t, _) -> match(t) } ?: return false
        val tap = Path().apply { moveTo(hit.second.exactCenterX(), hit.second.exactCenterY()) }
        return dispatch(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(tap, 0, 60)).build())
    }

    override fun back() { performGlobalAction(GLOBAL_ACTION_BACK) }

    // ---- CollectorHost ----

    override fun snapshot(): ScreenReader.Snapshot = ScreenReader.read(rootInActiveWindow)

    override suspend fun capture(caseId: String): ImageRef? {
        overlay?.setHiddenForCapture(true)
        delay(120) // 오버레이가 사라진 프레임이 그려지길 기다린다
        val bitmap = try { takeScreenshotBitmap() } finally { overlay?.setHiddenForCapture(false) }
        if (bitmap == null) return ImageRef(file = "blocked_${System.currentTimeMillis()}.jpg", captureBlocked = true)
        return withContext(Dispatchers.IO) { store.saveImage(caseId, bitmap) }.also { bitmap.recycle() }
    }

    private suspend fun takeScreenshotBitmap(): Bitmap? = suspendCancellableCoroutine { cont ->
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                val bmp = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                buffer.close()
                cont.resume(bmp)
            }
            override fun onFailure(errorCode: Int) = cont.resume(null)
        })
    }

    override suspend fun scrollBackward(snap: ScreenReader.Snapshot): Boolean {
        val b = snap.listBounds
        // 손가락으로 천천히 끌어내리고 잠깐 멈췄다 떼어, 관성 스크롤 없이 화면의 절반 남짓만 넘긴다.
        // 그래야 앞뒤 화면이 겹쳐 메시지를 빠짐없이 이어 붙일 수 있다.
        if (b != null && b.height() > 200) {
            val x = b.left + b.width() * 0.2f // 오른쪽의 오버레이를 피해 왼쪽을 끈다
            val from = b.top + b.height() * 0.25f
            val to = b.top + b.height() * 0.80f
            val move = Path().apply { moveTo(x, from); lineTo(x, to) }
            val hold = Path().apply { moveTo(x, to); lineTo(x, to + 1f) }
            val first = GestureDescription.StrokeDescription(move, 0, 450, true)
            val second = first.continueStroke(hold, 450, 250, false)
            if (dispatch(GestureDescription.Builder().addStroke(first).build()) &&
                dispatch(GestureDescription.Builder().addStroke(second).build())
            ) return true
        }
        return snap.list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) ?: false
    }

    private suspend fun dispatch(g: GestureDescription): Boolean = suspendCancellableCoroutine { cont ->
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) = cont.resume(true)
            override fun onCancelled(d: GestureDescription?) = cont.resume(false)
        }, null)
        if (!ok) cont.resume(false)
    }

    /** 사용자에게 보일 실패 문구. 서비스가 다시 붙느라 작업이 취소된 경우 등 영어 예외 문구는 그대로 보여 주지 않는다 */
    private fun failMessage(e: Throwable, fallback: String): String = when (e) {
        is kotlinx.coroutines.CancellationException -> "수집이 중간에 끊겼어요. 다시 시도해 주세요."
        else -> fallback
    }

    companion object {
        @Volatile var instance: CollectorService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, CollectorService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
