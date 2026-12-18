#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#include <string.h>

#include "bridge_helper.h"
#include "libclash.h"
#include "jni_helper.h"
#include "trace.h"

#include "version.h" // 添加当前编译core版本号变量


JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeInit(JNIEnv *env, jobject thiz,
                                                          jstring home,
                                                          jstring version_name, jint sdk_version) {
    TRACE_METHOD();

    scoped_string _home = get_string(home);
    scoped_string _version_name = get_string(version_name);
    char* _git_version = make_String(GIT_VERSION);

    coreInit(_home, _version_name, _git_version, sdk_version);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeReset(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    reset();
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeForceGc(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    forceGc();
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeSuspend(JNIEnv *env, jobject thiz,
                                                             jboolean suspended) {
    TRACE_METHOD();

    suspend((int) suspended);
}


JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryTunnelState(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = queryTunnelState();

    return new_string(response);
}

// 热切换内核运行模式（Rule / Global / Direct），不触发配置重载
JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeSetTunnelMode(JNIEnv *env, jobject thiz,
                                                                  jstring mode) {
    TRACE_METHOD();

    if (mode == NULL) {
        return JNI_FALSE;
    }

    scoped_string _mode = get_string(mode);

    return setTunnelMode(_mode) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryTrafficNow(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    uint64_t upload = 0l, download = 0l;

    queryNow(&upload, &download);

    return (jlong) (down_scale_traffic(upload) << 32u | down_scale_traffic(download));
}

JNIEXPORT jlong JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryTrafficTotal(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    uint64_t upload = 0l, download = 0l;

    queryTotal(&upload, &download);

    return (jlong) (down_scale_traffic(upload) << 32u | down_scale_traffic(download));
}

// 查询当前活跃连接列表与流量/内存快照 JSON
JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryConnections(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = queryConnections();

    return new_string(response);
}

// 按连接 ID 断开单条活跃连接
JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeCloseConnection(JNIEnv *env, jobject thiz,
                                                                     jstring id) {
    TRACE_METHOD();

    if (id == NULL) {
        return JNI_FALSE;
    }

    scoped_string _id = get_string(id);

    return closeConnection(_id) != 0 ? JNI_TRUE : JNI_FALSE;
}

// 断开全部活跃连接
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeCloseAllConnections(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    closeAllConnections();
}

// 查询当前分流规则列表 JSON
JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryRules(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = queryRules();

    return new_string(response);
}

// 运行时动态禁用或恢复指定下标的分流规则
JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeSetRuleDisabled(JNIEnv *env, jobject thiz,
                                                                     jint index,
                                                                     jboolean disabled) {
    TRACE_METHOD();

    return setRuleDisabled((int) index, (int) disabled) != 0 ? JNI_TRUE : JNI_FALSE;
}

// 清理内核 FakeIP 映射缓存
JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeFlushFakeIp(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    return flushFakeIp() != 0 ? JNI_TRUE : JNI_FALSE;
}

// 清理内核 DNS 缓存并重置上游 DNS 连接
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeClearDnsCache(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    clearDnsCache();
}

// 通过内核 DNS 引擎发起异步域名解析诊断
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryDns(JNIEnv *env, jobject thiz,
                                                              jobject callback,
                                                              jstring name,
                                                              jstring record_type) {
    TRACE_METHOD();

    jobject _callback = new_global(callback);
    scoped_string _name = name == NULL ? NULL : get_string(name);
    scoped_string _record_type = record_type == NULL ? NULL : get_string(record_type);

    queryDns(_callback, _name, _record_type);
}

// 异步在线更新指定 Geo 数据库（all / geoip / geosite / mmdb / asn）
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeUpdateGeoDatabases(JNIEnv *env, jobject thiz,
                                                                        jobject completable,
                                                                        jstring target) {
    TRACE_METHOD();

    jobject _completable = new_global(completable);
    scoped_string _target = target == NULL ? NULL : get_string(target);

    updateGeoDatabases(_completable, _target);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeNotifyDnsChanged(JNIEnv *env, jobject thiz,
                                                                      jstring dns_list) {
    TRACE_METHOD();

    scoped_string _dns_list = get_string(dns_list);

    notifyDnsChanged(_dns_list);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeNotifyTimeZoneChanged(JNIEnv *env, jobject thiz,
                                                                           jstring name, jint offset) {
    TRACE_METHOD();

    scoped_string _name = get_string(name);

    notifyTimeZoneChanged(_name, offset);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeNotifyInstalledAppChanged(JNIEnv *env,
                                                                               jobject thiz,
                                                                               jstring uid_list) {
    TRACE_METHOD();

    scoped_string _uid_list = get_string(uid_list);

    notifyInstalledAppsChanged(_uid_list);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeStartTun(JNIEnv *env, jobject thiz,
                                                              jint fd,
                                                              jstring stack,
                                                              jstring gateway,
                                                              jstring portal,
                                                              jstring dns,
                                                              jobject cb) {
    TRACE_METHOD();

    scoped_string _stack = get_string(stack);
    scoped_string _gateway = get_string(gateway);
    scoped_string _portal = get_string(portal);
    scoped_string _dns = get_string(dns);
    jobject _interface = new_global(cb);

    startTun(fd, _stack, _gateway, _portal, _dns, _interface);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeStopTun(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    stopTun();
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeStartHttp(JNIEnv *env, jobject thiz,
                                                               jstring listen_at) {
    TRACE_METHOD();

    scoped_string _listen_at = get_string(listen_at);

    scoped_string listened = startHttp(_listen_at);

    if (listened == NULL)
        return NULL;

    return new_string(listened);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeStopHttp(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    stopHttp();
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryGroupNames(JNIEnv *env, jobject thiz,
                                                                     jboolean exclude_not_selectable) {
    TRACE_METHOD();

    scoped_string response = queryGroupNames((int) exclude_not_selectable);

    return new_string(response);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryGroup(JNIEnv *env, jobject thiz,
                                                                jstring name, jstring mode) {
    TRACE_METHOD();

    scoped_string _name = get_string(name);
    scoped_string _mode = get_string(mode);

    scoped_string response = queryGroup(_name, _mode);

    if (response == NULL)
        return NULL;

    return new_string(response);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeHealthCheck(JNIEnv *env, jobject thiz,
                                                                 jobject completable,
                                                                 jstring name) {
    TRACE_METHOD();

    jobject _completable = new_global(completable);
    scoped_string _name = get_string(name);

    healthCheck(_completable, _name);
}

// 离线查询配置中的代理分组名称列表
JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryOfflineGroupNames(
        JNIEnv *env, jobject thiz,
        jstring profile_path,
        jboolean exclude_not_selectable,
        jstring age_secret_key) {
    TRACE_METHOD();

    scoped_string _profile_path = get_string(profile_path);
    scoped_string _age_secret_key = age_secret_key == NULL ? NULL : get_string(age_secret_key);

    scoped_string response = queryOfflineGroupNames(
            _profile_path, (int) exclude_not_selectable, _age_secret_key);

    if (response == NULL)
        return NULL;

    return new_string(response);
}

// 离线查询指定代理分组的节点列表与缓存延迟
JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryOfflineGroup(
        JNIEnv *env, jobject thiz,
        jstring profile_path,
        jstring name,
        jstring mode,
        jstring age_secret_key) {
    TRACE_METHOD();

    scoped_string _profile_path = get_string(profile_path);
    scoped_string _name = get_string(name);
    scoped_string _mode = get_string(mode);
    scoped_string _age_secret_key = age_secret_key == NULL ? NULL : get_string(age_secret_key);

    scoped_string response = queryOfflineGroup(
            _profile_path, _name, _mode, _age_secret_key);

    if (response == NULL)
        return NULL;

    return new_string(response);
}

// 离线对指定代理分组内的实际代理节点发起直连 URLTest 测速
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeOfflineHealthCheck(
        JNIEnv *env, jobject thiz,
        jobject completable,
        jstring profile_path,
        jstring name,
        jstring age_secret_key) {
    TRACE_METHOD();

    jobject _completable = new_global(completable);
    scoped_string _profile_path = get_string(profile_path);
    scoped_string _name = get_string(name);
    scoped_string _age_secret_key = age_secret_key == NULL ? NULL : get_string(age_secret_key);

    offlineHealthCheck(_completable, _profile_path, _name, _age_secret_key);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeHealthCheckAll(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    healthCheckAll();
}

JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativePatchSelector(JNIEnv *env, jobject thiz,
                                                                   jstring selector, jstring name) {
    TRACE_METHOD();

    scoped_string _selector = get_string(selector);
    scoped_string _name = get_string(name);

    return (jboolean) patchSelector(_selector, _name);
}

// 取消策略组的手动固定节点，恢复自动选择
JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeClearSelector(JNIEnv *env, jobject thiz,
                                                                   jstring selector) {
    TRACE_METHOD();

    if (selector == NULL) {
        return 0;
    }

    scoped_string _selector = get_string(selector);

    return (jboolean) clearSelector(_selector);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeLoad(JNIEnv *env, jobject thiz,
                                                          jobject completable, jstring path) {
    TRACE_METHOD();

    jobject _completable = new_global(completable);
    scoped_string _path = get_string(path);

    load(_completable, _path);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeFetchAndValid(JNIEnv *env, jobject thiz,
                                                                    jobject callback,
                                                                    jstring path,
                                                                    jstring url, jboolean force) {
    TRACE_METHOD();

    jobject _completable = new_global(callback);
    scoped_string _path = get_string(path);
    scoped_string _url = get_string(url);

    fetchAndValid(_completable, _path, _url, force);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeSetAgeSecretKey(JNIEnv *env, jobject thiz,
                                                                      jstring key) {
    TRACE_METHOD();

    if (key == NULL) {
        setAgeSecretKey(NULL);
        return;
    }

    scoped_string _key = get_string(key);

    setAgeSecretKey(_key);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeGenX25519KeyPair(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = genX25519KeyPair();

    if (response == NULL)
        return NULL;

    return new_string(response);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeGenHybridKeyPair(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = genHybridKeyPair();

    if (response == NULL)
        return NULL;

    return new_string(response);
}

JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeVeritySecretKeys(JNIEnv *env, jobject thiz,
                                                                      jstring secret_keys) {
    TRACE_METHOD();

    if (secret_keys == NULL)
        return 0;

    scoped_string _secret_keys = get_string(secret_keys);

    return (jboolean) veritySecretKeys(_secret_keys);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeToPublicKeys(JNIEnv *env, jobject thiz,
                                                                  jstring secret_keys) {
    TRACE_METHOD();

    if (secret_keys == NULL)
        return NULL;

    scoped_string _secret_keys = get_string(secret_keys);
    scoped_string response = toPublicKeys(_secret_keys);

    if (response == NULL)
        return NULL;

    return new_string(response);
}

JNIEXPORT jboolean JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeVerityPublicKeys(JNIEnv *env, jobject thiz,
                                                                      jstring public_keys) {
    TRACE_METHOD();

    if (public_keys == NULL)
        return 0;

    scoped_string _public_keys = get_string(public_keys);

    return (jboolean) verityPublicKeys(_public_keys);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryProviders(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = queryProviders();

    return new_string(response);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeUpdateProvider(JNIEnv *env, jobject thiz,
                                                                    jobject completable,
                                                                    jstring type,
                                                                    jstring name) {
    TRACE_METHOD();

    jobject _completable = new_global(completable);
    scoped_string _type = get_string(type);
    scoped_string _name = get_string(name);

    updateProvider(_completable, _type, _name);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeReadOverride(JNIEnv *env, jobject thiz,
                                                                  jint slot) {
    TRACE_METHOD();

    scoped_string response = readOverride(slot);

    return new_string(response);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeWriteOverride(JNIEnv *env, jobject thiz,
                                                                   jint slot,
                                                                   jstring content) {
    TRACE_METHOD();

    scoped_string _content = get_string(content);

    writeOverride(slot, _content);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeClearOverride(JNIEnv *env, jobject thiz,
                                                                   jint slot) {
    TRACE_METHOD();

    clearOverride(slot);
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeQueryConfiguration(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();

    scoped_string response = queryConfiguration();

    return new_string(response);
}

JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeSubscribeLogcat(JNIEnv *env, jobject thiz,
                                                                     jobject callback) {
    TRACE_METHOD();

    jobject _callback = new_global(callback);

    subscribeLogcat(_callback);
}

// 发起流媒体与 AI 平台解锁检测，结果通过回调逐项上报
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeCheckMediaUnlock(
        JNIEnv *env, jobject thiz,
        jobject callback,
        jstring task_id,
        jstring proxy_name,
        jstring service_ids) {
    TRACE_METHOD();

    jobject _callback = new_global(callback);
    scoped_string _task_id = task_id == NULL ? NULL : get_string(task_id);
    scoped_string _proxy_name = proxy_name == NULL ? NULL : get_string(proxy_name);
    scoped_string _service_ids = service_ids == NULL ? NULL : get_string(service_ids);

    checkMediaUnlock(_callback, _task_id, _proxy_name, _service_ids);
}

// 按任务 ID 主动中止正在进行的流媒体解锁检测
JNIEXPORT void JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeCancelMediaUnlock(
        JNIEnv *env, jobject thiz,
        jstring task_id) {
    TRACE_METHOD();

    if (task_id == NULL) {
        return;
    }

    scoped_string _task_id = get_string(task_id);

    cancelMediaUnlock(_task_id);
}


static jmethodID m_tun_interface_mark_socket;
static jmethodID m_tun_interface_query_socket_uid;
static jmethodID m_completable_complete;
static jmethodID m_completable_complete_exceptionally;
static jmethodID m_logcat_interface_received;
static jmethodID m_clash_exception;
static jmethodID m_fetch_callback_report;
static jmethodID m_fetch_callback_complete;
static jmethodID m_unlock_callback_report;
static jmethodID m_unlock_callback_complete;
static jmethodID m_dns_query_callback_complete;
static jmethodID m_open;
static jmethodID m_get_message;
static jclass c_clash_exception;
static jclass c_content;
static jobject o_unit;

static void call_tun_interface_mark_socket_impl(void *tun_interface, int fd) {
    TRACE_METHOD();

    ATTACH_JNI();

    (*env)->CallVoidMethod(env, (jobject) tun_interface,
                           (jmethodID) m_tun_interface_mark_socket,
                           (jint) fd);
}

static int call_tun_interface_query_socket_uid_impl(void *tun_interface, int protocol,
                                                    const char *source, const char *target) {
    TRACE_METHOD();

    ATTACH_JNI();

    return (*env)->CallIntMethod(env, (jobject) tun_interface,
                                 (jmethodID) m_tun_interface_query_socket_uid,
                                 (jint) protocol,
                                 (jstring) new_string(source),
                                 (jstring) new_string(target));
}

static void call_completable_complete_impl(void *completable, const char *exception) {
    TRACE_METHOD();

    ATTACH_JNI();

    if (exception == NULL) {
        (*env)->CallBooleanMethod(env,
                                  (jobject) completable,
                                  (jmethodID) m_completable_complete,
                                  (jobject) o_unit);
    } else {
        jthrowable _exception = (jthrowable)
                (*env)->NewObject(env,
                                  (jclass) c_clash_exception,
                                  (jmethodID) m_clash_exception,
                                  (jstring) new_string(exception)
                );

        (*env)->CallBooleanMethod(env,
                                  (jobject) completable,
                                  (jmethodID) m_completable_complete_exceptionally,
                                  (jobject) _exception);
    }
}

static void call_fetch_callback_report_impl(void *fetch_callback, const char *status_json) {
    TRACE_METHOD();

    ATTACH_JNI();

    jstring _status_json = new_string(status_json);

    (*env)->CallVoidMethod(env,
                           (jobject) fetch_callback,
                           (jmethodID) m_fetch_callback_report,
                           (jstring) _status_json);
}

static void call_fetch_callback_complete_impl(void *fetch_callback, const char *error) {
    TRACE_METHOD();

    ATTACH_JNI();

    jstring _error = NULL;

    if (error != NULL)
        _error = new_string(error);

    (*env)->CallVoidMethod(env,
                           (jobject) fetch_callback,
                           (jmethodID) m_fetch_callback_complete,
                           (jstring) _error);
}

// 将 Go 层产出的单项解锁结果 JSON 回调给 Kotlin 层
static void call_unlock_callback_report_impl(void *unlock_callback, const char *item_json) {
    TRACE_METHOD();

    if (item_json == NULL) {
        return;
    }

    ATTACH_JNI();

    jstring _item_json = new_string(item_json);

    (*env)->CallVoidMethod(env,
                           (jobject) unlock_callback,
                           (jmethodID) m_unlock_callback_report,
                           _item_json);

    jni_catch_exception(env);
    if (_item_json != NULL) {
        (*env)->DeleteLocalRef(env, _item_json);
    }
}

// 通知 Kotlin 层流媒体解锁任务结束（error 为 NULL 表示成功或取消结束）
static void call_unlock_callback_complete_impl(void *unlock_callback, const char *error) {
    TRACE_METHOD();

    ATTACH_JNI();

    jstring _error = NULL;
    if (error != NULL) {
        _error = new_string(error);
    }

    (*env)->CallVoidMethod(env,
                           (jobject) unlock_callback,
                           (jmethodID) m_unlock_callback_complete,
                           _error);

    jni_catch_exception(env);
    if (_error != NULL) {
        (*env)->DeleteLocalRef(env, _error);
    }
}

// 将 Go 层产出的 DNS 查询诊断结果 JSON 回调给 Kotlin 层
static void call_dns_query_callback_complete_impl(void *dns_callback, const char *result_json) {
    TRACE_METHOD();

    if (result_json == NULL) {
        return;
    }

    ATTACH_JNI();

    jstring _result_json = new_string(result_json);

    (*env)->CallVoidMethod(env,
                           (jobject) dns_callback,
                           (jmethodID) m_dns_query_callback_complete,
                           _result_json);

    jni_catch_exception(env);
    if (_result_json != NULL) {
        (*env)->DeleteLocalRef(env, _result_json);
    }
}

// 回调 Kotlin 层接收日志；返回非 0 表示通道已关闭或发生异常，通知 Go 侧取消订阅并释放引用
static int call_logcat_interface_received_impl(void *callback, const char *payload) {
    TRACE_METHOD();

    ATTACH_JNI();

    jstring _payload = new_string(payload);
    jboolean alive = (*env)->CallBooleanMethod(env,
                                               (jobject) callback,
                                               (jmethodID) m_logcat_interface_received,
                                               _payload);

    int has_exception = jni_catch_exception(env);
    if (_payload != NULL) {
        (*env)->DeleteLocalRef(env, _payload);
    }

    if (has_exception || alive == JNI_FALSE) {
        return 1;
    }

    return 0;
}

static int open_content_impl(const char *url, char *error, int error_length) {
    TRACE_METHOD();

    ATTACH_JNI();

    int fd = (*env)->CallStaticIntMethod(env, c_content, m_open, new_string(url));

    if ((*env)->ExceptionCheck(env)) {
        jthrowable exception = (*env)->ExceptionOccurred(env);

        (*env)->ExceptionClear(env);

        jstring message = (jstring) (*env)->CallObjectMethod(
                env,
                (jthrowable) exception,
                (jmethodID) m_get_message
        );

        if (message == NULL) {
            strncpy(error, "unknown", error_length - 1);
        } else {
            scoped_string _message = get_string(message);

            strncpy(error, _message, error_length - 1);
        }

        return -1;
    }

    return fd;
}

static void release_jni_object_impl(void *obj) {
    TRACE_METHOD();

    ATTACH_JNI();

    del_global((jobject) obj);
}

JNIEXPORT jint JNICALL
JNI_OnLoad(JavaVM *vm, void *reserved) {
    TRACE_METHOD();

    JNIEnv *env = NULL;

    if ((*vm)->GetEnv(vm, (void **) &env, JNI_VERSION_1_6) != JNI_OK)
        return JNI_ERR;

    initialize_jni(vm, env);

    jclass c_tun_interface = find_class("com/github/kr328/clash/core/bridge/TunInterface");
    jclass c_completable = find_class("kotlinx/coroutines/CompletableDeferred");
    jclass c_fetch_callback = find_class("com/github/kr328/clash/core/bridge/FetchCallback");
    jclass c_unlock_callback = find_class("com/github/kr328/clash/core/bridge/UnlockCheckCallback");
    jclass c_dns_query_callback = find_class("com/github/kr328/clash/core/bridge/DnsQueryCallback");
    jclass c_logcat_interface = find_class("com/github/kr328/clash/core/bridge/LogcatInterface");
    jclass _c_clash_exception = find_class("com/github/kr328/clash/core/bridge/ClashException");
    jclass _c_content = find_class("com/github/kr328/clash/core/bridge/Content");
    jclass c_throwable = find_class("java/lang/Throwable");
    jclass c_unit = find_class("kotlin/Unit");

    m_tun_interface_mark_socket = find_method(c_tun_interface, "markSocket",
                                              "(I)V");
    m_tun_interface_query_socket_uid = find_method(c_tun_interface, "querySocketUid",
                                                   "(ILjava/lang/String;Ljava/lang/String;)I");
    m_completable_complete = find_method(c_completable, "complete",
                                         "(Ljava/lang/Object;)Z");
    m_fetch_callback_report = find_method(c_fetch_callback, "report",
                                          "(Ljava/lang/String;)V");
    m_fetch_callback_complete = find_method(c_fetch_callback, "complete",
                                            "(Ljava/lang/String;)V");
    m_unlock_callback_report = find_method(c_unlock_callback, "report",
                                           "(Ljava/lang/String;)V");
    m_unlock_callback_complete = find_method(c_unlock_callback, "complete",
                                             "(Ljava/lang/String;)V");
    m_dns_query_callback_complete = find_method(c_dns_query_callback, "complete",
                                                "(Ljava/lang/String;)V");
    m_completable_complete_exceptionally = find_method(c_completable, "completeExceptionally",
                                                       "(Ljava/lang/Throwable;)Z");
    m_logcat_interface_received = find_method(c_logcat_interface, "received",
                                              "(Ljava/lang/String;)Z");
    m_clash_exception = find_method(_c_clash_exception, "<init>",
                                    "(Ljava/lang/String;)V");
    m_get_message = find_method(c_throwable, "getMessage",
                                "()Ljava/lang/String;");
    m_open = (*env)->GetStaticMethodID(env, _c_content, "open",
                                       "(Ljava/lang/String;)I");

    o_unit = (*env)->GetStaticObjectField(env, c_unit,
                                          (*env)->GetStaticFieldID(env, c_unit, "INSTANCE",
                                                                   "Lkotlin/Unit;"));

    c_clash_exception = (jclass) new_global(_c_clash_exception);
    c_content = (jclass) new_global(_c_content);
    o_unit = new_global(o_unit);

    mark_socket_func = &call_tun_interface_mark_socket_impl;
    query_socket_uid_func = &call_tun_interface_query_socket_uid_impl;
    complete_func = &call_completable_complete_impl;
    fetch_report_func = &call_fetch_callback_report_impl;
    fetch_complete_func = &call_fetch_callback_complete_impl;
    unlock_report_func = &call_unlock_callback_report_impl;
    unlock_complete_func = &call_unlock_callback_complete_impl;
    dns_query_complete_func = &call_dns_query_callback_complete_impl;
    logcat_received_func = &call_logcat_interface_received_impl;
    open_content_func = &open_content_impl;
    release_object_func = &release_jni_object_impl;

    return JNI_VERSION_1_6;
}

JNIEXPORT jstring JNICALL
Java_com_github_kr328_clash_core_bridge_Bridge_nativeCoreVersion(JNIEnv *env, jobject thiz) {
    TRACE_METHOD();
    
    char* Version = make_String(GIT_VERSION);

    return new_string(Version);
}
