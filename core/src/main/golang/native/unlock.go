package main

//#include "bridge.h"
import "C"

import (
	"strings"
	"unsafe"

	"cfa/native/unlock"
)

//export checkMediaUnlock
func checkMediaUnlock(callback unsafe.Pointer, taskId, proxyName, serviceIds C.c_string) {
	// C 侧入参在 JNI 调用返回后就会释放，必须在启动 goroutine 前拷贝为 Go 字符串。
	id := ""
	if taskId != nil {
		id = C.GoString(taskId)
	}

	proxy := ""
	if proxyName != nil {
		proxy = C.GoString(proxyName)
	}

	rawServiceIds := ""
	if serviceIds != nil {
		rawServiceIds = C.GoString(serviceIds)
	}

	var ids []string
	if rawServiceIds != "" {
		for _, part := range strings.Split(rawServiceIds, ",") {
			trimmed := strings.TrimSpace(part)
			if trimmed != "" {
				ids = append(ids, trimmed)
			}
		}
	}

	go func(id, proxy string, ids []string) {
		defer C.release_object(callback)

		err := unlock.Check(id, proxy, ids, func(item *unlock.UnlockItem) {
			if item == nil {
				return
			}
			C.unlock_report(callback, marshalJson(item))
		})

		C.unlock_complete(callback, marshalString(err))
	}(id, proxy, ids)
}

//export cancelMediaUnlock
func cancelMediaUnlock(taskId C.c_string) {
	if taskId == nil {
		return
	}

	unlock.Cancel(C.GoString(taskId))
}
