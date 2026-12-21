package com.shangkeschedule.ui.schoolselection.web

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 全局 JSON 序列化配置
 */
val bridgeJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * JS 与 Native 通信统一调用的消息外壳
 */
@Serializable
data class JsBridgeMessage(
    @SerialName("action") val action: String,
    @SerialName("callbackId") val callbackId: String? = null,
    @SerialName("payload") val payload: String? = null
)

// =========================================================================
// JS 接口 Payload 参数载荷定义
// =========================================================================

@Serializable
data class ShowToastPayload(
    val message: String
)

@Serializable
data class ShowAlertPayload(
    val titleText: String,
    val contentText: String,
    val confirmText: String? = null
)

@Serializable
data class ShowPromptPayload(
    val titleText: String,
    val tipText: String,
    val defaultText: String = "",
    val validatorJsFunction: String? = null
)

@Serializable
data class ShowSingleSelectionPayload(
    val titleText: String,
    val itemsJsonString: String,
    val defaultSelectedIndex: Int = -1
)

@Serializable
data class SaveCoursesPayload(
    val coursesJsonString: String
)

@Serializable
data class SaveConfigPayload(
    val configJsonString: String
)

@Serializable
data class SaveTimeSlotsPayload(
    val timeSlotsJsonString: String
)

/**
 * 「适配脚本回传抓取结果」的统一载荷（成绩 / 空教室 / 学业情况三种钩子共用）。
 *
 * [dataJsonString] 是钩子返回值的 JSON 串原文，由 Native 侧按用途各自的模型解析：
 * - 成绩：[ScannedGradePayload] 数组；
 * - 空教室：与 [EmptyClassroomRoom] 同形的对象数组；
 * - 学业：[ScannedStudyPayload] 对象。
 *
 * 为什么不在钩子侧就解析成强类型再逐个字段回传：三种用途的字段差异很大，
 * 且真正的模型定义在 Native（Kotlin）侧，保持「JS 只搬运 JSON、Native 负责解释」
 * 这条既有分工，接入新钩子时不必改协议。
 */
@Serializable
data class AdapterScanPayload(
    val dataJsonString: String = ""
)

/**
 * 适配脚本钩子「识别本页成绩」回传的单条成绩。
 *
 * 比通用脚本 [ScannedGrade] 多两个字段，因为**适配脚本知道学校自己的表结构**：
 * - [semester]：本校成绩页的学期（如「2024-2025-1」）。通用脚本一律落到「未标注学期」，
 *   适配脚本能把真实学期带回来，用户不必逐条改；
 * - [category]：课程性质（必修 / 选修 / 通识…），学业情况页按它分类统计学分，
 *   通用脚本只能读表里恰好有的「性质」列；
 * - [gradePoint]（v4.75.0）：**本校绩点**。这是各校按自己规则算出的既成事实
 *   （正方 V9 成绩接口的 `jd` 字段，如 "4.00"），本机换算表不可能对上；
 *   此前钩子不回传该字段，学校算出的绩点在抓取时被整列丢弃 —— 这正是
 *   「App 算出的绩点与学校对不上」的首要成因。
 */
@Serializable
data class ScannedGradePayload(
    val courseName: String = "",
    val credit: Double? = null,
    val scoreText: String = "",
    val semester: String? = null,
    val category: String? = null,
    val gradePoint: Double? = null
)

/**
 * 适配脚本钩子「识别学业情况」回传的培养方案信息（v4.75.0 起含课程清单）。
 *
 * 只有「要求」是学校侧的事实（培养方案规定的各类别应修学分 / 应修门数），
 * 「已获学分」「已修门数」永远由本机成绩表现算（见 `GradeRepository.computeStudyProgress`），
 * 因此钩子**不回传已修数据**——两份数据算学分必然打架。
 *
 * [courses] 是**可选**扩展：学校能把培养方案的课程清单抓出来时回传，
 * 于是「还没修 / 还没出成绩的课程」也能进本机统计。抓不到就留空
 * （页面会引导用户手填或粘贴导入），**不要为了凑数硬编码选择器**。
 */
@Serializable
data class ScannedStudyPayload(
    val requirements: List<ScannedStudyRequirementPayload> = emptyList(),
    val courses: List<ScannedCurriculumCoursePayload> = emptyList()
)

/** 单条培养方案学分 / 门数要求（v4.75.0 起含应修门数）。 */
@Serializable
data class ScannedStudyRequirementPayload(
    val category: String = "",
    val requiredCredits: Double = 0.0,
    /**
     * 该类别**应修门数**；null / <= 0 = 本校页面没给。
     * 正方 V9 学业情况页的类别行末尾带「共（N）门 通过（M）门」，N 即应修门数。
     */
    val requiredCourses: Int? = null
)

/**
 * 适配脚本钩子回传的一条培养方案课程（v4.75.0）。
 *
 * @param courseName 课程名；空白项会被丢弃。
 * @param category 课程类别，须与本机成绩的 `category` 对得上。
 * @param credit 该课程学分；null = 未知。
 * @param suggestedTerm 建议修读学期；null = 未知。
 */
@Serializable
data class ScannedCurriculumCoursePayload(
    val courseName: String = "",
    val category: String? = null,
    val credit: Double? = null,
    val suggestedTerm: String? = null
)

/**
 * 适配脚本错误上报。
 *
 * [kind] 取值：`adapter`（适配脚本自行抛出/Promise 拒绝）、`error`（window 未捕获异常）、
 * `unhandledrejection`（未处理的 Promise 拒绝）、`noEntry`（自动启动探测未找到入口）。
 * `noEntry` 的 [message] 只作为去重键，真正的用户文案由 Native 侧按语言给出。
 *
 * [hookRunning] 表示该错误**发生在能力钩子的调用窗口内**（R40-10）。全局 `error` /
 * `unhandledrejection` 监听器作用于整个 window，页面自身的异常也会走本上报；
 * Native 侧据此区分「钩子失败（应中止扫描并回落）」与「页面噪声（只留痕，不中止）」。
 * 缺省 false：老版本注入的脚本没有该字段时按最保守方式处理，不误伤正在跑的扫描。
 */
@Serializable
data class ReportErrorPayload(
    val kind: String = "",
    val message: String = "",
    val stack: String = "",
    val hookRunning: Boolean = false
)

// =========================================================================
// Helper 工具函数
// =========================================================================

/**
 * 构造响应 JS 端 Promise 的执行脚本
 *
 * @param callbackId 消息唯一下发 ID
 * @param isSuccess 是否成功响应 (true: resolve, false: reject)
 * @param resultRawJs 原生 JS 字符串或 JSON 对象字面量
 */
fun buildJsCallbackScript(callbackId: String, isSuccess: Boolean, resultRawJs: String): String {
    // callbackId 来自网页，必须 JSON 转义后再拼进脚本，避免闭合引号注入任意 JS 片段
    val safeCallbackId = bridgeJson.encodeToString(callbackId)
    return "window._shangkeNativeCallback($safeCallbackId, $isSuccess, $resultRawJs);"
}

// =========================================================================
// JS 端抹平与挂载初始化脚本
// =========================================================================

val JS_BRIDGE_INIT = """
(function() {
    if (window._shangkeBridgeInjected) return;
    window._shangkeBridgeInjected = true;

    var callbacks = {};
    var callbackCounter = 0;

    /**
     * 动态获取当前可用的 Native 发送管道
     * 不在初始化时死板锁定，避免空网站/初始化极早期 _shangkeNativeBridge 还没准备好导致失效
     */
    function postRawMessage(msg) {
        if (window._shangkeNativeBridge && typeof window._shangkeNativeBridge.postMessage === 'function') {
            window._shangkeNativeBridge.postMessage(msg);
            return;
        }
        if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.shangkeBridge) {
            window.webkit.messageHandlers.shangkeBridge.postMessage(msg);
            return;
        }
        if (typeof window.cefQuery === 'function') {
            window.cefQuery({ request: msg });
            return;
        }
        console.warn("[ShangKeBridge] Native bridge unavailable:", msg);
    }

    /**
     * 通用底层管道：将请求统一转为 JSON 发送给 Native
     */
    function postMessageToNative(action, payload, callbackId) {
        // 记录脚本已经自行开始工作（与用户交互或写入数据）。
        // 自执行型脚本一旦触发过这些动作，说明它不需要宿主再补调用入口函数，
        // 避免重复导入，也避免误报"未找到导入入口"。
        if (action === 'saveImportedCourses' || action === 'saveCourseConfig' || action === 'savePresetTimeSlots' ||
            action === 'showAlert' || action === 'showPrompt' || action === 'showSingleSelection') {
            window.__shangkeImportTriggered = true;
        }

        var msg = JSON.stringify({
            action: action,
            callbackId: callbackId || null,
            payload: payload ? JSON.stringify(payload) : null
        });

        postRawMessage(msg);
    }

    /**
     * 适配脚本 / 页面脚本的全局兜底错误上报。
     *
     * 背景：195 个内置适配脚本里有 130 个含网络请求却全文没有 .catch，
     * 脚本一旦抛错就彻底静默——用户只看到"点了执行导入没反应"。
     * 这里把未捕获异常与未处理的 Promise 拒绝统一回传 Native，
     * 由 Native 侧给出本地化提示并复位导入运行状态。
     */
    var reportedErrorKeys = {};
    var reportedErrorCount = 0;
    window.__shangkeScriptErrorReported = false;

    // hookRunning：R40-10 标记该错误是否发生在钩子调用窗口内（见两个全局监听器）。
    function reportScriptError(kind, message, stack, hookRunning) {
        try {
            var text = String(message == null ? '' : message);
            var key = kind + '|' + text;
            // 同一段错误只报一次；页面自身脚本风暴式抛错时最多报 5 条，避免刷屏
            if (reportedErrorKeys[key]) return;
            if (reportedErrorCount >= 5) return;
            reportedErrorKeys[key] = true;
            reportedErrorCount++;
            window.__shangkeScriptErrorReported = true;
            postMessageToNative('reportAdapterError', {
                kind: kind,
                message: text,
                stack: String(stack == null ? '' : stack),
                hookRunning: hookRunning === true
            });
        } catch (ignored) {
            // 上报失败时不再抛出，避免递归触发 error 事件
        }
    }

    // 适配脚本显式抛出的错误（含其返回 Promise 的拒绝）
    window.__shangkeReportScriptError = function(error) {
        reportScriptError('adapter', (error && error.message) || error, (error && error.stack) || '');
    };

    // 自动启动探测未找到入口：让 Native 侧复位「执行导入」并给出多语言提示
    window.__shangkeReportNoEntry = function(message) {
        reportScriptError('noEntry', message, '');
    };

    // R40-10：**钩子执行窗口标记**。
    // 这两个监听器作用于整个 window（随 JS_BRIDGE_INIT 注入每一个页面），而 Native 侧
    // 曾把「当前有扫描在跑」直接等同于「这条错误属于该扫描」⇒ 教务页面自身的任意 JS 异常
    // （第三方脚本、页面 bug）在学业扫描在途时会被判成钩子失败。而学业没有通用回落，
    // 只能弹「没读到」，用户被误导且钩子可能本来正常。
    // 修法：钩子调用脚本在调用前后置/清 __shangkeHookRunning；只有窗口内的错误才带
    // hookRunning 标记，Native 侧据此判断归属，窗口外的错误照常上报但**不**中止扫描。
    window.addEventListener('error', function(event) {
        // 过滤资源加载失败（img / script 404 之类），它们没有可读的错误信息
        if (!event || !event.message) return;
        var location = event.filename ? (event.filename + ':' + event.lineno) : '';
        reportScriptError(
            'error',
            event.message,
            (event.error && event.error.stack) || location,
            window.__shangkeHookRunning === true
        );
    });

    window.addEventListener('unhandledrejection', function(event) {
        var reason = event && event.reason;
        reportScriptError(
            'unhandledrejection',
            (reason && reason.message) || reason || 'Unhandled promise rejection',
            (reason && reason.stack) || '',
            window.__shangkeHookRunning === true
        );
    });

    /**
     * Native 异步逻辑完成后的响应全局入口
     */
    window._shangkeNativeCallback = function(callbackId, isSuccess, result) {
        var cb = callbacks[callbackId];
        if (cb) {
            if (isSuccess) {
                cb.resolve(result);
            } else {
                cb.reject(result);
            }
            delete callbacks[callbackId];
        }
    };

    // 1. 异步 Promise 调用的 JS 接口
    var shangkeBridgePromise = {
        showAlert: function(titleText, contentText, confirmText) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                postMessageToNative('showAlert', {
                    titleText: titleText || '',
                    contentText: contentText || '',
                    confirmText: confirmText || null
                }, id);
            });
        },
        showPrompt: function(titleText, tipText, defaultText, validatorJsFunction) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                postMessageToNative('showPrompt', {
                    titleText: titleText || '',
                    tipText: tipText || '',
                    defaultText: defaultText || '',
                    validatorJsFunction: validatorJsFunction || ''
                }, id);
            });
        },
        showSingleSelection: function(titleText, items, defaultSelectedIndex) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                var itemsJson = (typeof items === 'string') ? items : JSON.stringify(items || []);
                postMessageToNative('showSingleSelection', {
                    titleText: titleText || '',
                    itemsJsonString: itemsJson,
                    defaultSelectedIndex: defaultSelectedIndex !== undefined ? defaultSelectedIndex : -1
                }, id);
            });
        },
        saveImportedCourses: function(coursesJsonString) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                postMessageToNative('saveImportedCourses', { coursesJsonString: coursesJsonString }, id);
            });
        },
        saveCourseConfig: function(configJsonString) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                postMessageToNative('saveCourseConfig', { configJsonString: configJsonString }, id);
            });
        },
        savePresetTimeSlots: function(timeSlotsJsonString) {
            return new Promise(function(resolve, reject) {
                var id = 'cb_' + (++callbackCounter) + '_' + Date.now();
                callbacks[id] = { resolve: resolve, reject: reject };
                postMessageToNative('savePresetTimeSlots', { timeSlotsJsonString: timeSlotsJsonString }, id);
            });
        }
    };

    /**
     * 导入会话内的适配脚本提示去重。
     *
     * 195 个内置适配脚本自己会弹「导入成功：N 条课程安排」「正在获取课表数据…」这类
     * 提示，与 Native 侧的结果提示、底部「正在执行导入脚本…」状态条语义完全重复；
     * 而 ToastManager 是 CONFLATED 语义（新消息直接覆盖旧消息），两条一起发只会
     * 互相顶掉，用户看到哪条取决于时序。这里统一静默「成功」「进行中」两类语义，
     * 把结果提示的话语权收到 Native 侧 —— 一处改动覆盖全部适配脚本。
     *
     * 错误类信息一律原样放行：脚本的报错（「未能获取课表数据…」「未找到课表表格」）
     * 比 Native 的通用文案更有信息量，静默掉反而让用户无从排查。
     */
    /**
     * 本次注入是否只为「调用能力钩子」（成绩 / 空教室 / 学业）。
     *
     * R41-03：能力钩子的注入会带上**整份适配脚本**（钩子是脚本里声明的，不注入就没有），
     * 而全仓有 **121 处**顶层 `runImportFlow()` / `run()` 自启动（实测示例：
     * `chaoxing_jiaowu/chaoxing.js:727`、`GLMU/glmu.js:244`、`CMC/cmc_01.js:333`、
     * `CJLU/cjlu.js:343`；`GLMU/glmu.js:157` 第一步就 `await promptUserToStart()`）。
     * 用户点「识别本页成绩」会弹出「XX 教务系统课表导入 / 请确认登录」对话框；点确定后
     * `saveImportedCourses(...)` 因 `importTableId` 为 null 弹「未选择课表」，最后
     * `notifyTaskCompletion` 让 Native 按 `Idle` 分派而**把用户导航离开成绩页**。
     *
     * 该缺陷此前只在 3 个脚本里各自打补丁（`NTU/ntu.js:503-512` 注释自陈），属
     * **协议层缺陷被脚本层局部掩盖**。这里改为协议层单点守卫：钩子上下文中，
     * 凡「需要用户确认」的桥接调用一律以「用户取消」语义 resolve，脚本导入流程随即
     * 安静退出；真正走课表导入时该标志为 false，行为完全不变。
     */
    function isHookOnlyContext() {
        return window.__shangkeHookOnly === true;
    }

    function shouldSuppressAdapterToast(message) {
        if (!window.__shangkeImportActive) return false;
        var text = String(message == null ? '' : message);
        if (!text) return false;
        // 先判错误语义：带失败/异常字样的提示绝不静默
        if (/失败|錯誤|错误|出错|出錯|未能|无法|無法|异常|異常|重试|重試/.test(text)) return false;
        // 成功类：导入/匯入 + 成功/完成，或 成功/完成 + 导入/匯入/添加/写入
        if (/(导入|匯入)/.test(text) && /(成功|完成)/.test(text)) return true;
        if (/(成功|完成)/.test(text) && /(导入|匯入|添加|新增|写入|寫入)/.test(text)) return true;
        // 配套数据的成功提示（作息时间 / 学期配置的保存、同步、设置）由课程落库那条统一代表
        if (/(成功|完成)/.test(text) && /(保存|儲存|同步|设置|設定|作息|学期|學期|时间段|時間段)/.test(text)) return true;
        // 进行中 / 启动类：与底部常驻状态条重复
        if (/正在|请稍候|請稍候|请等待|請等待|加载中|載入中|处理中|處理中|启动|啟動|开始|開始/.test(text)) return true;
        return false;
    }

    // 2. 单向/同步调用的 JS 接口
    var shangkeBridge = {
        showToast: function(message) {
            if (shouldSuppressAdapterToast(message)) return;
            postMessageToNative('showToast', { message: message });
        },
        notifyTaskCompletion: function() {
            // 会话结束：脚本后续自发提示（用户继续在教务页操作）恢复正常显示
            window.__shangkeImportActive = false;
            postMessageToNative('notifyTaskCompletion');
        }
    };

    // 3. 挂载全局对象
    window.shangkeBridgePromise = shangkeBridgePromise;
    window.shangkeBridge = shangkeBridge;

    // 4. 早期脚本兼容层
    // 一部分适配脚本（尤其是各大通用教务平台脚本）直接调用全局 Bridge / BRIDGE 对象，
    // 若不提供该对象，脚本会在首次调用时抛出 ReferenceError 而整体中断，表现为"点击导入无反应"。
    // 这里将旧命名统一映射到当前 Bridge 实现，使新旧脚本无需修改即可共存。
    function createLegacyBridge() {
        var taskFinished = false;

        function finishTask() {
            if (taskFinished) return;
            taskFinished = true;
            shangkeBridge.notifyTaskCompletion();
        }

        return {
            showToast: function(message) {
                shangkeBridge.showToast(message);
            },
            showAlert: function(titleText, contentText, confirmText) {
                // R41-03：钩子上下文里一律视为「用户不参与」⇒ 脚本按取消分支安静退出。
                if (isHookOnlyContext()) return Promise.resolve(false);
                window.__shangkeImportTriggered = true;
                return shangkeBridgePromise.showAlert(titleText, contentText, confirmText);
            },
            showPrompt: function(titleText, tipText, defaultText, validatorJsFunction) {
                // R41-03：钩子上下文里一律视为「用户不参与」，返回 null 表示无输入。
                if (isHookOnlyContext()) return Promise.resolve(null);
                window.__shangkeImportTriggered = true;
                return shangkeBridgePromise.showPrompt(titleText, tipText, defaultText, validatorJsFunction);
            },
            showSingleSelection: function(titleText, items, defaultSelectedIndex) {
                // R41-03：同上，钩子上下文中直接回落到默认项。
                if (isHookOnlyContext()) return Promise.resolve(defaultSelectedIndex);
                window.__shangkeImportTriggered = true;
                return shangkeBridgePromise.showSingleSelection(titleText, items, defaultSelectedIndex);
            },
            saveImportedCourses: function(coursesJsonString) {
                // 旧脚本不会主动通知任务完成，保存成功后由兼容层代为收尾，
                // 保证导入完成后能自动回到课表页面。
                return shangkeBridgePromise.saveImportedCourses(coursesJsonString).then(function(result) {
                    finishTask();
                    return result;
                });
            },
            saveCourseConfig: function(configJsonString) {
                return shangkeBridgePromise.saveCourseConfig(configJsonString);
            },
            savePresetTimeSlots: function(timeSlotsJsonString) {
                return shangkeBridgePromise.savePresetTimeSlots(timeSlotsJsonString);
            },
            notifyTaskCompletion: function() {
                finishTask();
            }
        };
    }

    var legacyBridge = createLegacyBridge();
    window.Bridge = legacyBridge;
    window.BRIDGE = legacyBridge;

    // 旧版兼容接口
    window.AndroidBridgePromise = shangkeBridgePromise;
    window.AndroidBridge = shangkeBridge;
})();
""".trimIndent()

/**
 * 适配脚本执行后的自动启动探测脚本。
 *
 * 早期适配脚本执行时往往只把抓取函数挂载到 window（例如 window.zhengfangImport），
 * 等待外部再次触发，导致用户点击"执行导入"后只弹出一句提示而没有实际导入动作。
 * 该脚本负责探测并调用这些入口函数，使一次点击即可完成导入。
 */
val JS_IMPORT_AUTOSTART = """
(function() {
    if (window.__shangkeImportTriggered) return;

    function notify(message) {
        if (window.shangkeBridge && typeof window.shangkeBridge.showToast === 'function') {
            window.shangkeBridge.showToast(message);
        }
    }

    function reportError(error) {
        // 优先走 Native 错误上报：Native 侧负责多语言文案并复位「执行导入」的运行状态；
        // 页面未注入新版 Bridge 时回退到原生 Toast。
        if (typeof window.__shangkeReportScriptError === 'function') {
            window.__shangkeReportScriptError(error);
        } else {
            notify('导入失败：' + (error && error.message ? error.message : error));
        }
    }

    var entry = null;

    // 1. 适配脚本显式声明的统一入口（最可靠，不依赖任何全局属性枚举行为）
    if (typeof window.shangkeImportEntry === 'function') {
        entry = window.shangkeImportEntry;
    }

    // 2. 约定入口名
    if (!entry) {
        var preferredNames = ['startImport', 'runImport', 'scheduleImport', 'importCourses', 'importSchedule'];
        for (var p = 0; p < preferredNames.length && !entry; p++) {
            if (typeof window[preferredNames[p]] === 'function') {
                entry = window[preferredNames[p]];
            }
        }
    }

    // 3. 兜底：扫描适配脚本本次新挂载到 window 上的 *Import 函数
    if (!entry) {
        var beforeKeys = window.__shangkeWindowKeysBefore || [];
        var seen = {};
        for (var i = 0; i < beforeKeys.length; i++) {
            seen[beforeKeys[i]] = true;
        }

        try {
            var currentKeys = Object.keys(window);
            for (var n = 0; n < currentKeys.length; n++) {
                var key = currentKeys[n];
                if (seen[key]) continue;
                if (/(^|[a-z0-9])[Ii]mport${'$'}/.test(key) && typeof window[key] === 'function') {
                    entry = window[key];
                    break;
                }
            }
        } catch (e) {
            // 部分教务页面对 window 枚举有限制，忽略即可
        }
    }

    if (!entry) {
        // 自启动型适配器无法在此刻被识别：它们在顶层直接调用自己的入口函数（如 runImportFlow），
        // 入口名不符合上述探测规则，但流程其实已经跑起来了；要等异步流程走到桥接回调
        // （showToast/showAlert/saveImportedCourses 等）才会置位 __shangkeImportTriggered。
        // 因此这里不立即报错，而是给一个宽限期后再判定，避免误报"未找到导入入口"。
        // 注意：切勿改为"扩大入口名单后直接调用"——那会让已自启动的适配器并发跑两遍。
        setTimeout(function () {
            if (window.__shangkeImportTriggered) return; // 适配器已自行启动，静默
            if (window.__shangkeScriptErrorReported) return; // 脚本已经报过错，不重复提示
            // 导入实际没跑起来：结束会话态，否则之后教务页自身的提示会被静默
            window.__shangkeImportActive = false;
            var noEntryMessage = '未找到导入入口，请确认已打开课表页面后重试，或改用文本导入。';
            if (typeof window.__shangkeReportNoEntry === 'function') {
                // 交给 Native：既能复位「执行导入」按钮，又能按当前语言给出提示
                window.__shangkeReportNoEntry(noEntryMessage);
            } else {
                notify(noEntryMessage);
            }
        }, 1500);
        return;
    }

    try {
        var result = entry();
        if (result && typeof result.catch === 'function') {
            result.catch(reportError);
        }
    } catch (e) {
        reportError(e);
    }
})();
""".trimIndent()

/**
 * 「一键导航到课表」注入脚本。
 *
 * 在教务系统网页内寻找课表入口并跳转，供底部栏按钮调用。
 * 优先级：适配脚本显式声明的 `window.shangkeNavigateToTimetable()` → DOM 文本探测。
 * 探测时优先匹配更长、更精确的菜单文案（课表查询 / 学生课表 / 课表…），
 * 命中后点击其最近的 `a` / `button` / `[onclick]` 祖先节点。
 *
 * 返回值（供 evaluateJavascript 回调解析）：`found` 命中并已触发跳转，`notfound` 未找到入口。
 */
val JS_NAVIGATE_TO_TIMETABLE = """
(function() {
    try {
        // 1. 适配脚本显式声明的跳转入口（最可靠）
        if (typeof window.shangkeNavigateToTimetable === 'function') {
            try {
                window.shangkeNavigateToTimetable();
                return 'found';
            } catch (e) {
                // 入口抛错时回落到 DOM 探测
            }
        }

        // 2. DOM 文本探测：长关键词优先级更高
        var keywords = ['课表查询', '学生课表', '我的课表', '理论课表', '班级课表', '课表信息', '课程表', '课表', 'timetable', 'schedule'];

        function isVisible(el) {
            if (!el || typeof el.getBoundingClientRect !== 'function') return false;
            var rect = el.getBoundingClientRect();
            if (rect.width < 2 || rect.height < 2) return false;
            if (typeof window.getComputedStyle === 'function') {
                var style = window.getComputedStyle(el);
                if (style && (style.display === 'none' || style.visibility === 'hidden')) return false;
            }
            return true;
        }

        var candidates = document.querySelectorAll('a, button, [onclick], li, td');
        var best = null;
        var bestScore = -1;

        for (var i = 0; i < candidates.length; i++) {
            var el = candidates[i];
            if (!isVisible(el)) continue;
            var text = (el.textContent || '').replace(/\s+/g, '').trim();
            if (!text || text.length > 24) continue;
            var hay = text.toLowerCase();
            for (var k = 0; k < keywords.length; k++) {
                var needle = keywords[k].toLowerCase();
                if (hay.indexOf(needle) === -1) continue;
                // 关键词越长越精确；同分时元素文本越短越像一个独立入口
                var score = needle.length * 100 - text.length;
                if (score > bestScore) {
                    bestScore = score;
                    best = el;
                }
            }
        }

        if (!best) return 'notfound';

        var trigger = best;
        if (typeof best.closest === 'function') {
            trigger = best.closest('a, button, [onclick]') || best;
        }
        if (trigger.tagName === 'A' && trigger.href) {
            trigger.target = '_self';
        }
        trigger.click();
        return 'found';
    } catch (e) {
        return 'notfound';
    }
})();
""".trimIndent()

/**
 * 组装最终注入 WebView 的导入脚本。
 *
 * @param tableId 导入的目标课表 ID
 * @param adapterJsCode 适配脚本源码
 */
fun buildImportScript(tableId: String, adapterJsCode: String): String {
    val safeTableId = bridgeJson.encodeToString(tableId)
    return """
    window.currentTableId = $safeTableId;
    window.__shangkeImportTriggered = false;
    // 导入会话开始：期间的「成功」「进行中」类适配脚本提示由 shouldSuppressAdapterToast 静默
    // R41-03：进入真正的课表导入会话前，显式撤销钩子上下文标志（防御性）。
    // 探针/调用脚本已在注入结束后清标志，此处再清一次是为了覆盖「注入脚本抛异常、
    // 末尾的清标志语句没跑到」的情形 —— 残留 true 会让后续导入静默失去确认弹窗。
    window.__shangkeHookOnly = false;
    window.__shangkeImportActive = true;
    window.__shangkeWindowKeysBefore = Object.keys(window);
    $adapterJsCode
    ;$JS_IMPORT_AUTOSTART
    """.trimIndent()
}
