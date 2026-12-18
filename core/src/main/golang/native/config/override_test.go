package config

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"

	"github.com/metacubex/mihomo/constant"
)

func setupTestOverrideHome(t *testing.T) string {
	t.Helper()

	prevHome := constant.Path.HomeDir()
	tempHome := t.TempDir()
	constant.SetHomeDir(tempHome)
	ClearOverride(OverrideSlotSession)

	t.Cleanup(func() {
		ClearOverride(OverrideSlotSession)
		constant.SetHomeDir(prevHome)
	})

	return tempHome
}

func TestOverridePersistReadWriteClear(t *testing.T) {
	homeDir := setupTestOverrideHome(t)

	// 文件不存在时返回默认空对象
	if got := ReadOverride(OverrideSlotPersist); got != defaultPersistOverride {
		t.Fatalf("default persist override = %q, want %q", got, defaultPersistOverride)
	}

	first := `{"mode":"global","ipv6":true,"extra":"long-value-for-truncate-check"}`
	WriteOverride(OverrideSlotPersist, first)
	if got := ReadOverride(OverrideSlotPersist); got != first {
		t.Fatalf("read after first write = %q, want %q", got, first)
	}

	// 覆盖写入更短的内容，确认不会残留旧字节
	second := `{"mode":"rule"}`
	WriteOverride(OverrideSlotPersist, second)
	if got := ReadOverride(OverrideSlotPersist); got != second {
		t.Fatalf("read after overwrite = %q, want %q", got, second)
	}

	// 确认原子写完成后目录中没有残留临时文件
	entries, err := os.ReadDir(homeDir)
	if err != nil {
		t.Fatalf("ReadDir failed: %v", err)
	}
	for _, entry := range entries {
		if strings.HasSuffix(entry.Name(), ".tmp") {
			t.Fatalf("unexpected leftover temp file: %s", entry.Name())
		}
	}

	ClearOverride(OverrideSlotPersist)
	if got := ReadOverride(OverrideSlotPersist); got != defaultPersistOverride {
		t.Fatalf("read after clear = %q, want %q", got, defaultPersistOverride)
	}
}

func TestOverridePersistNoFDLeak(t *testing.T) {
	homeDir := setupTestOverrideHome(t)

	for i := 0; i < 200; i++ {
		payload := fmt.Sprintf(`{"mode":"rule","seq":%d}`, i)
		WriteOverride(OverrideSlotPersist, payload)
		if got := ReadOverride(OverrideSlotPersist); got != payload {
			t.Fatalf("iteration %d: got %q, want %q", i, got, payload)
		}
	}

	// 在 Windows 上若存在未关闭的 FD，删除文件会直接报共享冲突错误
	target := filepath.Join(homeDir, "override.json")
	if err := os.Remove(target); err != nil {
		t.Fatalf("remove override.json failed (possible FD leak): %v", err)
	}
}

func TestOverrideSessionReadWriteClear(t *testing.T) {
	setupTestOverrideHome(t)

	if got := ReadOverride(OverrideSlotSession); got != defaultSessionOverride {
		t.Fatalf("default session override = %q, want %q", got, defaultSessionOverride)
	}

	payload := `{"mode":"direct"}`
	WriteOverride(OverrideSlotSession, payload)
	if got := ReadOverride(OverrideSlotSession); got != payload {
		t.Fatalf("session read = %q, want %q", got, payload)
	}

	ClearOverride(OverrideSlotSession)
	if got := ReadOverride(OverrideSlotSession); got != defaultSessionOverride {
		t.Fatalf("session after clear = %q, want %q", got, defaultSessionOverride)
	}
}

func TestOverrideConcurrentAccess(t *testing.T) {
	homeDir := setupTestOverrideHome(t)

	validPayloads := map[string]bool{
		defaultPersistOverride: true,
		`{"mode":"rule"}`:      true,
		`{"mode":"global"}`:    true,
		`{"mode":"direct"}`:    true,
	}
	writes := []string{
		`{"mode":"rule"}`,
		`{"mode":"global"}`,
		`{"mode":"direct"}`,
	}

	var wg sync.WaitGroup
	errCh := make(chan error, 64)

	// 并发读写与清理 Session 槽位
	for g := 0; g < 8; g++ {
		wg.Add(1)
		go func(id int) {
			defer wg.Done()
			for i := 0; i < 100; i++ {
				switch (id + i) % 3 {
				case 0:
					WriteOverride(OverrideSlotSession, writes[i%len(writes)])
				case 1:
					got := ReadOverride(OverrideSlotSession)
					if !validPayloads[got] {
						errCh <- fmt.Errorf("unexpected session payload: %q", got)
						return
					}
				case 2:
					ClearOverride(OverrideSlotSession)
				}
			}
		}(g)
	}

	// 并发读写与清理 Persist 槽位
	for g := 0; g < 6; g++ {
		wg.Add(1)
		go func(id int) {
			defer wg.Done()
			for i := 0; i < 40; i++ {
				switch (id + i) % 3 {
				case 0:
					WriteOverride(OverrideSlotPersist, writes[i%len(writes)])
				case 1:
					got := ReadOverride(OverrideSlotPersist)
					if !validPayloads[got] {
						errCh <- fmt.Errorf("unexpected persist payload: %q", got)
						return
					}
				case 2:
					ClearOverride(OverrideSlotPersist)
				}
			}
		}(g)
	}

	wg.Wait()
	close(errCh)

	for err := range errCh {
		t.Fatal(err)
	}

	entries, err := os.ReadDir(homeDir)
	if err != nil {
		t.Fatalf("ReadDir failed: %v", err)
	}
	for _, entry := range entries {
		if strings.HasSuffix(entry.Name(), ".tmp") {
			t.Fatalf("unexpected leftover temp file after concurrent writes: %s", entry.Name())
		}
	}
}
