#include "bridge.h"
#include "trace.h"

void (*mark_socket_func)(void *tun_interface, int fd);

int (*query_socket_uid_func)(void *tun_interface, int protocol, const char *source, const char *target);

void (*complete_func)(void *completable, const char *exception);

void (*fetch_report_func)(void *fetch_callback, const char *status_json);

void (*fetch_complete_func)(void *fetch_callback, const char *error);

void (*unlock_report_func)(void *unlock_callback, const char *item_json);

void (*unlock_complete_func)(void *unlock_callback, const char *error);

void (*dns_query_complete_func)(void *dns_callback, const char *result_json);

int (*logcat_received_func)(void *logcat_interface, const char *payload);

int (*open_content_func)(const char *url, char *error, int error_length);

void (*release_object_func)(void *obj);

void mark_socket(void *interface, int fd) {
    TRACE_METHOD();

    mark_socket_func(interface, fd);
}

int query_socket_uid(void *interface, int protocol, char *source, char *target) {
    TRACE_METHOD();

    int result = query_socket_uid_func(interface, protocol, source, target);

    free(source);
    free(target);

    return result;
}

void complete(void *obj, char *error) {
    TRACE_METHOD();

    complete_func(obj, error);

    free(error);
}

void fetch_complete(void *fetch_callback, char *exception) {
    TRACE_METHOD();

    fetch_complete_func(fetch_callback, exception);

    free(exception);
}

void fetch_report(void *fetch_callback, char *json_status) {
    TRACE_METHOD();

    fetch_report_func(fetch_callback, json_status);

    free(json_status);
}

// 回调单项流媒体解锁结果并释放 Go 侧分配的 JSON 字符串
void unlock_report(void *unlock_callback, char *item_json) {
    TRACE_METHOD();

    unlock_report_func(unlock_callback, item_json);

    free(item_json);
}

// 回调流媒体解锁任务完成状态并释放 Go 侧分配的错误字符串
void unlock_complete(void *unlock_callback, char *error) {
    TRACE_METHOD();

    unlock_complete_func(unlock_callback, error);

    free(error);
}

// 回调内置 DNS 查询结果 JSON 并释放 Go 侧分配的字符串
void dns_query_complete(void *dns_callback, char *result_json) {
    TRACE_METHOD();

    dns_query_complete_func(dns_callback, result_json);

    free(result_json);
}

int logcat_received(void *logcat_interface, char *payload) {
    TRACE_METHOD();

    int result = logcat_received_func(logcat_interface, payload);

    free(payload);

    return result;
}

int open_content(char *url, char *error, int error_length) {
    TRACE_METHOD();

    int result = open_content_func(url, error, error_length);

    free(url);

    return result;
}

void release_object(void *obj) {
    TRACE_METHOD();

    release_object_func(obj);
}

void log_info(char *msg) {
    __android_log_write(ANDROID_LOG_INFO, TAG, msg);

    free(msg);
}

void log_error(char *msg) {
    __android_log_write(ANDROID_LOG_ERROR, TAG, msg);

    free(msg);
}

void log_warn(char *msg) {
    __android_log_write(ANDROID_LOG_WARN, TAG, msg);

    free(msg);
}

void log_debug(char *msg) {
    __android_log_write(ANDROID_LOG_DEBUG, TAG, msg);

    free(msg);
}

void log_verbose(char *msg) {
    __android_log_write(ANDROID_LOG_VERBOSE, TAG, msg);

    free(msg);
}
