package unlock

import (
	"context"
	"errors"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const (
	// 单次全量检测允许的最大并发请求数，平衡速度与代理节点负载。
	maxConcurrentChecks = 4
	// 单个平台的检测超时上限，超时自动标记为 Failed。
	singleCheckTimeout = 15 * time.Second
)

type serviceSpec struct {
	id   string
	name string
	fn   func(ctx context.Context, p *probeClients) *UnlockItem
}

var allServices = []serviceSpec{
	{id: ServiceNetflix, name: netflixName, fn: checkNetflix},
	{id: ServiceYouTube, name: youtubeName, fn: checkYouTube},
	{id: ServiceDisneyPlus, name: disneyName, fn: checkDisneyPlus},
	{id: ServiceChatGPT, name: chatgptName, fn: checkChatGPT},
	{id: ServiceGemini, name: geminiName, fn: checkGemini},
	{id: ServiceClaude, name: claudeName, fn: checkClaude},
	{id: ServiceTikTok, name: tiktokName, fn: checkTikTok},
	{id: ServiceSpotify, name: spotifyName, fn: checkSpotify},
	{id: ServiceBilibiliHkMcTw, name: bilibiliHkMcTwName, fn: checkBilibiliHkMcTw},
}

type runningTask struct {
	seq    uint64
	cancel context.CancelFunc
}

var (
	taskSeq      atomic.Uint64
	activeTaskMu sync.Mutex
	activeTasks  = make(map[string]runningTask)
)

// Cancel 主动中止指定任务 ID 正在进行的解锁检测。
func Cancel(taskID string) {
	if taskID == "" {
		return
	}

	activeTaskMu.Lock()
	task, exists := activeTasks[taskID]
	if exists {
		delete(activeTasks, taskID)
	}
	activeTaskMu.Unlock()

	if exists && task.cancel != nil {
		task.cancel()
	}
}

// Check 对指定节点（proxyName 为空时走当前运行模式和分流规则）执行流媒体解锁检测。
// serviceIDs 为空时执行全部 9 项，非空时仅执行指定项（支持单卡片重测）。
// 每完成一项都会通过 onItem 实时回调给上层；若任务被外部取消则静默结束返回 nil。
func Check(taskID, proxyName string, serviceIDs []string, onItem func(item *UnlockItem)) error {
	clients, err := newProbeClients(strings.TrimSpace(proxyName))
	if err != nil {
		return err
	}
	defer clients.close()

	specs := resolveServices(serviceIDs)
	if len(specs) == 0 {
		return errors.New("no valid unlock check service specified")
	}

	parentCtx, cancel := context.WithCancel(context.Background())
	if taskID != "" {
		seq := taskSeq.Add(1)
		activeTaskMu.Lock()
		prev, hasPrev := activeTasks[taskID]
		activeTasks[taskID] = runningTask{seq: seq, cancel: cancel}
		activeTaskMu.Unlock()

		// 同一 taskID 若存在旧任务，先取消旧任务避免结果串写。
		if hasPrev && prev.cancel != nil {
			prev.cancel()
		}

		defer func() {
			activeTaskMu.Lock()
			if current, ok := activeTasks[taskID]; ok && current.seq == seq {
				delete(activeTasks, taskID)
			}
			activeTaskMu.Unlock()
			cancel()
		}()
	} else {
		defer cancel()
	}

	sem := make(chan struct{}, maxConcurrentChecks)
	var wg sync.WaitGroup

	for _, spec := range specs {
		if parentCtx.Err() != nil {
			break
		}

		cancelled := false
		select {
		case <-parentCtx.Done():
			cancelled = true
		case sem <- struct{}{}:
		}
		if cancelled {
			break
		}
		if parentCtx.Err() != nil {
			<-sem
			break
		}

		wg.Add(1)
		go func(s serviceSpec) {
			defer wg.Done()
			defer func() { <-sem }()

			itemCtx, itemCancel := context.WithTimeout(parentCtx, singleCheckTimeout)
			defer itemCancel()

			result := s.fn(itemCtx, clients)
			// 如果整体任务已被主动取消，不再回推过期的单项结果。
			if parentCtx.Err() != nil {
				return
			}
			if result == nil {
				result = newResult(s.id, s.name, StatusFailed, "", "")
			}
			if onItem != nil {
				onItem(result)
			}
		}(spec)
	}

	wg.Wait()
	return nil
}

func resolveServices(serviceIDs []string) []serviceSpec {
	if len(serviceIDs) == 0 {
		return allServices
	}

	wanted := make(map[string]struct{}, len(serviceIDs))
	for _, raw := range serviceIDs {
		id := strings.TrimSpace(raw)
		if id != "" {
			wanted[id] = struct{}{}
		}
	}

	result := make([]serviceSpec, 0, len(wanted))
	for _, spec := range allServices {
		if _, ok := wanted[spec.id]; ok {
			result = append(result, spec)
		}
	}
	return result
}
