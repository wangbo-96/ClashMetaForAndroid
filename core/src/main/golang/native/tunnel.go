package main

//#include "bridge.h"
import "C"

import (
	"unsafe"

	"cfa/native/app"
	"cfa/native/config"
	"cfa/native/tunnel"
)

//export queryTunnelState
func queryTunnelState() *C.char {
	mode := tunnel.QueryMode()

	response := &struct {
		Mode string `json:"mode"`
	}{mode}

	return marshalJson(response)
}

//export setTunnelMode
func setTunnelMode(mode C.c_string) C.int {
	if mode == nil {
		return 0
	}

	if tunnel.SetMode(C.GoString(mode)) {
		return 1
	}

	return 0
}

//export queryNow
func queryNow(upload, download *C.uint64_t) {
	up, down := tunnel.Now()

	*upload = C.uint64_t(up)
	*download = C.uint64_t(down)
}

//export queryTotal
func queryTotal(upload, download *C.uint64_t) {
	up, down := tunnel.Total()

	*upload = C.uint64_t(up)
	*download = C.uint64_t(down)
}

//export queryGroupNames
func queryGroupNames(excludeNotSelectable C.int) *C.char {
	return marshalJson(tunnel.QueryProxyGroupNames(excludeNotSelectable != 0))
}

//export queryGroup
func queryGroup(name C.c_string, sortMode C.c_string) *C.char {
	n := C.GoString(name)
	s := C.GoString(sortMode)

	mode := tunnel.Default

	switch s {
	case "Title":
		mode = tunnel.Title
	case "Delay":
		mode = tunnel.Delay
	}

	response := tunnel.QueryProxyGroup(n, mode, app.SubtitlePattern())

	if response == nil {
		return nil
	}

	return marshalJson(response)
}

//export healthCheck
func healthCheck(completable unsafe.Pointer, name C.c_string) {
	go func(name string) {
		// 确保测速回调完成后释放 JNI GlobalRef，避免引用泄漏
		defer C.release_object(completable)

		tunnel.HealthCheck(name)

		C.complete(completable, nil)
	}(C.GoString(name))
}

//export queryOfflineGroupNames
func queryOfflineGroupNames(profilePath C.c_string, excludeNotSelectable C.int, ageSecretKey C.c_string) *C.char {
	p := C.GoString(profilePath)
	k := ""
	if ageSecretKey != nil {
		k = C.GoString(ageSecretKey)
	}

	return marshalJson(config.QueryOfflineProxyGroupNames(p, excludeNotSelectable != 0, k))
}

//export queryOfflineGroup
func queryOfflineGroup(profilePath, name, sortMode, ageSecretKey C.c_string) *C.char {
	p := C.GoString(profilePath)
	n := C.GoString(name)
	s := C.GoString(sortMode)
	k := ""
	if ageSecretKey != nil {
		k = C.GoString(ageSecretKey)
	}

	mode := tunnel.Default
	switch s {
	case "Title":
		mode = tunnel.Title
	case "Delay":
		mode = tunnel.Delay
	}

	response := config.QueryOfflineProxyGroup(p, n, mode, k)
	if response == nil {
		return nil
	}

	return marshalJson(response)
}

//export offlineHealthCheck
func offlineHealthCheck(completable unsafe.Pointer, profilePath, name, ageSecretKey C.c_string) {
	p := C.GoString(profilePath)
	n := C.GoString(name)
	k := ""
	if ageSecretKey != nil {
		k = C.GoString(ageSecretKey)
	}

	go func(profilePath, name, ageSecretKey string) {
		defer C.release_object(completable)

		config.OfflineHealthCheck(profilePath, name, ageSecretKey)

		C.complete(completable, nil)
	}(p, n, k)
}

//export healthCheckAll
func healthCheckAll() {
	tunnel.HealthCheckAll()
}

//export patchSelector
func patchSelector(selector, name C.c_string) C.int {
	s := C.GoString(selector)
	n := C.GoString(name)

	if tunnel.PatchSelector(s, n) {
		return 1
	}

	return 0
}

//export clearSelector
func clearSelector(selector C.c_string) C.int {
	s := C.GoString(selector)

	if tunnel.ClearSelector(s) {
		return 1
	}

	return 0
}

//export queryProviders
func queryProviders() *C.char {
	return marshalJson(tunnel.QueryProviders())
}

//export updateProvider
func updateProvider(completable unsafe.Pointer, pType C.c_string, name C.c_string) {
	go func(pType, name string) {
		C.complete(completable, marshalString(tunnel.UpdateProvider(pType, name)))

		C.release_object(completable)
	}(C.GoString(pType), C.GoString(name))
}

//export suspend
func suspend(suspended C.int) {
	tunnel.Suspend(suspended != 0)
}

//export queryConnections
func queryConnections() *C.char {
	return marshalJson(tunnel.QueryConnections())
}

//export closeConnection
func closeConnection(id C.c_string) C.int {
	if id == nil {
		return 0
	}

	if tunnel.CloseConnection(C.GoString(id)) {
		return 1
	}

	return 0
}

//export closeAllConnections
func closeAllConnections() {
	tunnel.CloseAllConnections()
}

//export queryRules
func queryRules() *C.char {
	return marshalJson(tunnel.QueryRules())
}

//export setRuleDisabled
func setRuleDisabled(index C.int, disabled C.int) C.int {
	if tunnel.SetRuleDisabled(int(index), disabled != 0) {
		return 1
	}

	return 0
}

//export flushFakeIp
func flushFakeIp() C.int {
	if tunnel.FlushFakeIP() {
		return 1
	}

	return 0
}

//export clearDnsCache
func clearDnsCache() {
	tunnel.ClearDnsCache()
}

//export queryDns
func queryDns(callback unsafe.Pointer, name, recordType C.c_string) {
	// C 字符串在 JNI 调用返回后释放，需先拷贝为 Go 字符串再启动异步查询
	n := ""
	if name != nil {
		n = C.GoString(name)
	}
	t := ""
	if recordType != nil {
		t = C.GoString(recordType)
	}

	go func(name, recordType string) {
		defer C.release_object(callback)

		result := tunnel.QueryDNS(name, recordType)
		C.dns_query_complete(callback, marshalJson(result))
	}(n, t)
}
