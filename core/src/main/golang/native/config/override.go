package config

import (
	"io"
	"os"
	"path/filepath"
	"sync"

	"github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/log"
)

type OverrideSlot int

const (
	OverrideSlotPersist OverrideSlot = iota
	OverrideSlotSession
)

const defaultPersistOverride = `{}`
const defaultSessionOverride = `{}`

var (
	// 分别保护持久化覆写文件与会话级内存覆写的并发读写
	persistOverrideMu sync.RWMutex
	sessionOverrideMu sync.RWMutex
	sessionOverride   = defaultSessionOverride
)

func overridePersistPath() string {
	return constant.Path.Resolve("override.json")
}

func ReadOverride(slot OverrideSlot) string {
	switch slot {
	case OverrideSlotPersist:
		persistOverrideMu.RLock()
		defer persistOverrideMu.RUnlock()

		file, err := os.OpenFile(overridePersistPath(), os.O_RDONLY, 0600)
		if err != nil {
			return defaultPersistOverride
		}
		defer file.Close()

		buf, err := io.ReadAll(file)
		if err != nil {
			return defaultPersistOverride
		}

		return string(buf)
	case OverrideSlotSession:
		sessionOverrideMu.RLock()
		defer sessionOverrideMu.RUnlock()

		return sessionOverride
	}

	return ""
}

func WriteOverride(slot OverrideSlot, content string) {
	switch slot {
	case OverrideSlotPersist:
		persistOverrideMu.Lock()
		defer persistOverrideMu.Unlock()

		targetPath := overridePersistPath()
		dir := filepath.Dir(targetPath)
		if err := os.MkdirAll(dir, 0700); err != nil {
			log.Warnln("Create persist override dir failed: %s", err.Error())
			return
		}

		// 先写入同目录临时文件并落盘，再通过 Rename 原子替换，防止中途异常导致配置损坏或 FD 泄漏
		tmpFile, err := os.CreateTemp(dir, "override-*.tmp")
		if err != nil {
			log.Warnln("Create persist override temp file failed: %s", err.Error())
			return
		}

		tmpPath := tmpFile.Name()
		closed := false
		cleanupTmp := true
		defer func() {
			if !closed {
				_ = tmpFile.Close()
			}
			if cleanupTmp {
				_ = os.Remove(tmpPath)
			}
		}()

		if _, err := tmpFile.WriteString(content); err != nil {
			log.Warnln("Write persist override temp file failed: %s", err.Error())
			return
		}

		if err := tmpFile.Sync(); err != nil {
			log.Warnln("Sync persist override temp file failed: %s", err.Error())
			return
		}

		err = tmpFile.Close()
		closed = true
		if err != nil {
			log.Warnln("Close persist override temp file failed: %s", err.Error())
			return
		}

		if err := os.Rename(tmpPath, targetPath); err != nil {
			log.Warnln("Replace persist override failed: %s", err.Error())
			return
		}

		cleanupTmp = false
	case OverrideSlotSession:
		sessionOverrideMu.Lock()
		defer sessionOverrideMu.Unlock()

		sessionOverride = content
	}
}

func ClearOverride(slot OverrideSlot) {
	switch slot {
	case OverrideSlotPersist:
		persistOverrideMu.Lock()
		defer persistOverrideMu.Unlock()

		_ = os.Remove(overridePersistPath())
	case OverrideSlotSession:
		sessionOverrideMu.Lock()
		defer sessionOverrideMu.Unlock()

		sessionOverride = defaultSessionOverride
	}
}
