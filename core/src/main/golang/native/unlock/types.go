package unlock

import "time"

// UnlockStatus 表示流媒体或 AI 服务的标准化解锁状态。
type UnlockStatus string

const (
	StatusPending       UnlockStatus = "Pending"
	StatusYes           UnlockStatus = "Yes"
	StatusOriginalsOnly UnlockStatus = "OriginalsOnly"
	StatusSoon          UnlockStatus = "Soon"
	StatusNo            UnlockStatus = "No"
	StatusFailed        UnlockStatus = "Failed"
)

// 支持检测的 9 个服务固定标识，与 Kotlin 端 UnlockItem 保持一致。
const (
	ServiceNetflix        = "netflix"
	ServiceYouTube        = "youtube"
	ServiceDisneyPlus     = "disney_plus"
	ServiceChatGPT        = "chatgpt"
	ServiceGemini         = "gemini"
	ServiceClaude         = "claude"
	ServiceTikTok         = "tiktok"
	ServiceSpotify        = "spotify"
	ServiceBilibiliHkMcTw = "bilibili_hk_mc_tw"
)

// UnlockItem 表示单个平台的解锁检测结果。
type UnlockItem struct {
	ID        string       `json:"id"`
	Name      string       `json:"name"`
	Status    UnlockStatus `json:"status"`
	Region    string       `json:"region,omitempty"`
	Detail    string       `json:"detail,omitempty"`
	CheckTime int64        `json:"checkTime"`
}

func newResult(id, name string, status UnlockStatus, region, detail string) *UnlockItem {
	return &UnlockItem{
		ID:        id,
		Name:      name,
		Status:    status,
		Region:    normalizeRegionCode(region),
		Detail:    detail,
		CheckTime: time.Now().UnixMilli(),
	}
}
