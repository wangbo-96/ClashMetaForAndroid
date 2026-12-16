package unlock

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"sync"
)

const (
	netflixName        = "Netflix"
	youtubeName        = "YouTube Premium"
	disneyName         = "Disney+"
	chatgptName        = "ChatGPT"
	geminiName         = "Gemini"
	claudeName         = "Claude"
	tiktokName         = "TikTok"
	spotifyName        = "Spotify"
	bilibiliHkMcTwName = "Bilibili (HK/MO/TW)"

	disneyAuthHeader = "Bearer ZGlzbmV5JmJyb3dzZXImMS4wLjA.Cu56AgSfBTDag5NiRA81oLHkDZfu5L3CKadnefEAY84"
	disneyDeviceURL  = "https://disney.api.edge.bamgrid.com/devices"
	disneyTokenURL   = "https://disney.api.edge.bamgrid.com/token"
	disneyGraphQLURL = "https://disney.api.edge.bamgrid.com/graph/v1/device/graphql"

	bilibiliHkMcTwURL = "https://api.bilibili.com/pgc/player/web/playurl?avid=18281381&cid=29892777&qn=0&type=&otype=json&ep_id=183799&fourk=1&fnver=0&fnval=16&module=bangumi"
)

var (
	geminiBlockedCodes = map[string]struct{}{
		"CHN": {}, "RUS": {}, "BLR": {}, "CUB": {}, "IRN": {},
		"PRK": {}, "SYR": {}, "HKG": {}, "MAC": {},
	}

	claudeBlockedCodes = map[string]struct{}{
		"AF": {}, "BY": {}, "CN": {}, "CU": {}, "HK": {},
		"IR": {}, "KP": {}, "MO": {}, "RU": {}, "SY": {},
	}
)

// ==================== 公共 HTTP 与文本解析工具 ====================

func doGet(ctx context.Context, client *http.Client, targetURL string, headers map[string]string) (*http.Response, string, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, targetURL, nil)
	if err != nil {
		return nil, "", err
	}
	for k, v := range headers {
		req.Header.Set(k, v)
	}

	resp, err := client.Do(req)
	if err != nil {
		return nil, "", err
	}
	defer resp.Body.Close()

	bodyBytes, err := io.ReadAll(io.LimitReader(resp.Body, maxResponseBytes))
	if err != nil {
		return resp, "", err
	}
	return resp, string(bodyBytes), nil
}

func getTraceLocation(ctx context.Context, client *http.Client, traceURL string) string {
	resp, body, err := doGet(ctx, client, traceURL, nil)
	if err != nil || resp == nil {
		return ""
	}
	for _, line := range strings.Split(body, "\n") {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "loc=") {
			return strings.TrimSpace(strings.TrimPrefix(line, "loc="))
		}
	}
	return ""
}

func extractQuotedField(body, key string) string {
	token := `"` + key + `"`
	idx := strings.Index(body, token)
	if idx < 0 {
		return ""
	}
	rest := body[idx+len(token):]
	colonIdx := strings.IndexByte(rest, ':')
	if colonIdx < 0 {
		return ""
	}
	val := strings.TrimLeft(rest[colonIdx+1:], " \t\r\n")
	if !strings.HasPrefix(val, `"`) {
		return ""
	}
	val = val[1:]
	endIdx := strings.IndexByte(val, '"')
	if endIdx < 0 {
		return ""
	}
	return val[:endIdx]
}

func classifyRestrictedHTTPStatus(code int) (UnlockStatus, string, bool) {
	if code == http.StatusForbidden || code == http.StatusUnavailableForLegalReasons {
		return StatusNo, fmt.Sprintf("HTTP %d", code), true
	}
	if code < 200 || code >= 300 {
		return StatusFailed, fmt.Sprintf("HTTP %d", code), true
	}
	return "", "", false
}

// ==================== 1. Netflix ====================

type fastSpeedtestResponse struct {
	Targets []struct {
		Location struct {
			Country string `json:"country"`
		} `json:"location"`
	} `json:"targets"`
}

func checkNetflix(ctx context.Context, p *probeClients) *UnlockItem {
	// 并发测试两部代表性非自制版权剧，精准区分“完整解锁”与“仅限自制剧”。
	var (
		status1, status2 int
		err1, err2       error
		wg               sync.WaitGroup
	)
	wg.Add(2)
	go func() {
		defer wg.Done()
		status1, err1 = checkNetflixTitle(ctx, p.client, "81280792")
	}()
	go func() {
		defer wg.Done()
		status2, err2 = checkNetflixTitle(ctx, p.client, "70143836")
	}()
	wg.Wait()

	if err1 != nil || err2 != nil {
		// 影片页面请求失败时，用 fast.com CDN 接口补充确认是否被封禁或网络异常。
		cdnStatus, cdnRegion, cdnDetail := checkNetflixFastCDN(ctx, p.client)
		if cdnStatus == StatusNo {
			return newResult(ServiceNetflix, netflixName, StatusNo, "", cdnDetail)
		}
		if cdnStatus == StatusYes {
			return newResult(ServiceNetflix, netflixName, StatusYes, cdnRegion, "CDN")
		}
		return newResult(ServiceNetflix, netflixName, StatusFailed, "", "")
	}

	if status1 == http.StatusForbidden || status2 == http.StatusForbidden {
		return newResult(ServiceNetflix, netflixName, StatusNo, "", "IP Banned")
	}

	if status1 == http.StatusNotFound && status2 == http.StatusNotFound {
		region := queryNetflixRegion(ctx, p)
		return newResult(ServiceNetflix, netflixName, StatusOriginalsOnly, region, "")
	}

	if status1 == http.StatusOK || status2 == http.StatusOK {
		region := queryNetflixRegion(ctx, p)
		return newResult(ServiceNetflix, netflixName, StatusYes, region, "")
	}

	return newResult(
		ServiceNetflix,
		netflixName,
		StatusFailed,
		"",
		fmt.Sprintf("HTTP %d/%d", status1, status2),
	)
}

func checkNetflixTitle(ctx context.Context, client *http.Client, titleID string) (int, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://www.netflix.com/title/"+titleID, nil)
	if err != nil {
		return 0, err
	}
	resp, err := client.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
	return resp.StatusCode, nil
}

func queryNetflixRegion(ctx context.Context, p *probeClients) string {
	// 优先通过不自动跳转请求读取 Location 中的地区前缀（如 https://www.netflix.com/jp-en/title/80018499）。
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://www.netflix.com/title/80018499", nil)
	if err == nil {
		resp, doErr := p.noRedirect.Do(req)
		if doErr == nil {
			defer resp.Body.Close()
			_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 1024))
			loc := resp.Header.Get("Location")
			if loc != "" {
				if parsed, parseErr := url.Parse(loc); parseErr == nil {
					parts := strings.Split(strings.Trim(parsed.Path, "/"), "/")
					if len(parts) > 0 && parts[0] != "" && parts[0] != "title" {
						if normalized := normalizeRegionCode(parts[0]); normalized != "" {
							return normalized
						}
					}
				}
			}
			// 美区通常直接返回 200 且无地区前缀跳转。
			if resp.StatusCode == http.StatusOK {
				return "US"
			}
		}
	}

	// 兜底从 fast.com 获取 Netflix 节点归属地。
	_, region, _ := checkNetflixFastCDN(ctx, p.client)
	return region
}

func checkNetflixFastCDN(ctx context.Context, client *http.Client) (UnlockStatus, string, string) {
	fastURL := "https://api.fast.com/netflix/speedtest/v2?https=true&token=YXNkZmFzZGxmbnNkYWZoYXNkZmhrYWxm&urlCount=5"
	resp, body, err := doGet(ctx, client, fastURL, nil)
	if err != nil || resp == nil {
		return StatusFailed, "", ""
	}
	if resp.StatusCode == http.StatusForbidden {
		return StatusNo, "", "IP Banned"
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return StatusFailed, "", fmt.Sprintf("HTTP %d", resp.StatusCode)
	}
	var parsed fastSpeedtestResponse
	if err := json.Unmarshal([]byte(body), &parsed); err != nil || len(parsed.Targets) == 0 {
		return StatusFailed, "", ""
	}
	return StatusYes, parsed.Targets[0].Location.Country, ""
}

// ==================== 2. YouTube Premium ====================

func checkYouTube(ctx context.Context, p *probeClients) *UnlockItem {
	// 附带 SOCS=CAI Cookie，减少欧洲节点被 Google 隐私同意页拦截导致的误报。
	headers := map[string]string{
		"Cookie": "SOCS=CAI",
	}
	resp, body, err := doGet(ctx, p.client, "https://www.youtube.com/premium?hl=en", headers)
	if err != nil || resp == nil {
		return newResult(ServiceYouTube, youtubeName, StatusFailed, "", "")
	}

	region := extractYouTubeRegion(body)
	lower := strings.ToLower(body)

	unavailableMarkers := []string{
		"youtube premium is not available in your country",
		"premium is not available in your country",
		"premium is not available in your region",
	}
	for _, marker := range unavailableMarkers {
		if strings.Contains(lower, marker) {
			return newResult(ServiceYouTube, youtubeName, StatusNo, region, "")
		}
	}

	if resp.StatusCode >= 200 && resp.StatusCode < 300 {
		availableMarkers := []string{
			"youtube premium",
			"ad-free",
			`"browseid":"spunlimited"`,
		}
		for _, marker := range availableMarkers {
			if strings.Contains(lower, marker) {
				return newResult(ServiceYouTube, youtubeName, StatusYes, region, "")
			}
		}
	}

	return newResult(ServiceYouTube, youtubeName, StatusFailed, region, fmt.Sprintf("HTTP %d", resp.StatusCode))
}

func extractYouTubeRegion(body string) string {
	for _, key := range []string{"GL", "countryCode", "country_code"} {
		if val := extractQuotedField(body, key); val != "" {
			if normalized := normalizeRegionCode(val); normalized != "" {
				return normalized
			}
		}
	}

	// 兜底匹配 HTML 标签 id="country-code">XX<。
	for _, attr := range []string{`id="country-code"`, `id='country-code'`} {
		idx := strings.Index(body, attr)
		if idx < 0 {
			continue
		}
		rest := body[idx+len(attr):]
		gt := strings.IndexByte(rest, '>')
		if gt < 0 {
			continue
		}
		rest = rest[gt+1:]
		lt := strings.IndexByte(rest, '<')
		if lt < 0 {
			continue
		}
		if normalized := normalizeRegionCode(rest[:lt]); normalized != "" {
			return normalized
		}
	}

	return ""
}

// ==================== 3. Disney+ ====================

type disneyDeviceResp struct {
	Assertion string `json:"assertion"`
}

type disneyTokenResp struct {
	RefreshToken string `json:"refresh_token"`
}

func checkDisneyPlus(ctx context.Context, p *probeClients) *UnlockItem {
	assertion, errItem := disneyGetAssertion(ctx, p.client)
	if errItem != nil {
		return errItem
	}

	refreshToken, errItem := disneyGetRefreshToken(ctx, p.client, assertion)
	if errItem != nil {
		return errItem
	}

	unavailable := disneyIsPageUnavailable(ctx, p.client)

	graphPayload := map[string]any{
		"query": "mutation refreshToken($input: RefreshTokenInput!) { refreshToken(refreshToken: $input) { activeSession { sessionId } } }",
		"variables": map[string]any{
			"input": map[string]any{
				"refreshToken": refreshToken,
			},
		},
	}
	payloadBytes, err := json.Marshal(graphPayload)
	if err != nil {
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodPost, disneyGraphQLURL, bytes.NewReader(payloadBytes))
	if err != nil {
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	req.Header.Set("Authorization", disneyAuthHeader)
	req.Header.Set("Content-Type", "application/json")

	resp, err := p.client.Do(req)
	if err != nil {
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	defer resp.Body.Close()

	bodyBytes, err := io.ReadAll(io.LimitReader(resp.Body, maxResponseBytes))
	if err != nil || resp.StatusCode < 200 || resp.StatusCode >= 300 || len(bodyBytes) == 0 {
		if fallback := disneyFallbackRegion(ctx, p.client); fallback != nil {
			return fallback
		}
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", fmt.Sprintf("HTTP %d", resp.StatusCode))
	}

	var data any
	if err := json.Unmarshal(bodyBytes, &data); err != nil {
		if fallback := disneyFallbackRegion(ctx, p.client); fallback != nil {
			return fallback
		}
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}

	region, ok := findJSONString(data, "countryCode")
	if !ok || region == "" {
		if fallback := disneyFallbackRegion(ctx, p.client); fallback != nil {
			return fallback
		}
		return newResult(ServiceDisneyPlus, disneyName, StatusNo, "", "")
	}

	normalized := normalizeRegionCode(region)
	if normalized == "JP" {
		return newResult(ServiceDisneyPlus, disneyName, StatusYes, normalized, "")
	}

	if unavailable {
		return newResult(ServiceDisneyPlus, disneyName, StatusNo, normalized, "")
	}

	supported, found := findJSONBool(data, "inSupportedLocation")
	if !found {
		return newResult(ServiceDisneyPlus, disneyName, StatusFailed, normalized, "")
	}
	if supported {
		return newResult(ServiceDisneyPlus, disneyName, StatusYes, normalized, "")
	}
	return newResult(ServiceDisneyPlus, disneyName, StatusSoon, normalized, "")
}

func disneyGetAssertion(ctx context.Context, client *http.Client) (string, *UnlockItem) {
	body := `{"deviceFamily":"browser","applicationRuntime":"chrome","deviceProfile":"windows","attributes":{}}`
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, disneyDeviceURL, strings.NewReader(body))
	if err != nil {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	req.Header.Set("Authorization", disneyAuthHeader)
	req.Header.Set("Content-Type", "application/json")

	resp, err := client.Do(req)
	if err != nil {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	defer resp.Body.Close()

	if resp.StatusCode == http.StatusForbidden {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusNo, "", "IP Banned")
	}

	var parsed disneyDeviceResp
	if err := json.NewDecoder(io.LimitReader(resp.Body, maxResponseBytes)).Decode(&parsed); err != nil || parsed.Assertion == "" {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", fmt.Sprintf("HTTP %d", resp.StatusCode))
	}
	return parsed.Assertion, nil
}

func disneyGetRefreshToken(ctx context.Context, client *http.Client, assertion string) (string, *UnlockItem) {
	form := url.Values{}
	form.Set("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
	form.Set("latitude", "0")
	form.Set("longitude", "0")
	form.Set("platform", "browser")
	form.Set("subject_token", assertion)
	form.Set("subject_token_type", "urn:bamtech:params:oauth:token-type:device")

	req, err := http.NewRequestWithContext(ctx, http.MethodPost, disneyTokenURL, strings.NewReader(form.Encode()))
	if err != nil {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	req.Header.Set("Authorization", disneyAuthHeader)
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")

	resp, err := client.Do(req)
	if err != nil {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	defer resp.Body.Close()

	bodyBytes, err := io.ReadAll(io.LimitReader(resp.Body, maxResponseBytes))
	if err != nil {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", "")
	}
	bodyText := string(bodyBytes)

	if resp.StatusCode == http.StatusForbidden ||
		strings.Contains(bodyText, "forbidden-location") ||
		strings.Contains(bodyText, "403 ERROR") {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusNo, "", "IP Banned")
	}

	var parsed disneyTokenResp
	if err := json.Unmarshal(bodyBytes, &parsed); err != nil || parsed.RefreshToken == "" {
		return "", newResult(ServiceDisneyPlus, disneyName, StatusFailed, "", fmt.Sprintf("HTTP %d", resp.StatusCode))
	}
	return parsed.RefreshToken, nil
}

func disneyIsPageUnavailable(ctx context.Context, client *http.Client) bool {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://disneyplus.com", nil)
	if err != nil {
		return true
	}
	resp, err := client.Do(req)
	if err != nil {
		return true
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))

	finalURL := strings.ToLower(resp.Request.URL.String())
	return strings.Contains(finalURL, "preview") || strings.Contains(finalURL, "unavailable")
}

func disneyFallbackRegion(ctx context.Context, client *http.Client) *UnlockItem {
	resp, body, err := doGet(ctx, client, "https://www.disneyplus.com/", nil)
	if err != nil || resp == nil {
		return nil
	}
	region := extractQuotedField(body, "region")
	if region == "" {
		return nil
	}
	return newResult(ServiceDisneyPlus, disneyName, StatusYes, region, "")
}

func findJSONString(node any, key string) (string, bool) {
	switch v := node.(type) {
	case map[string]any:
		if raw, exists := v[key]; exists {
			if s, ok := raw.(string); ok {
				return s, true
			}
		}
		for _, child := range v {
			if s, ok := findJSONString(child, key); ok {
				return s, true
			}
		}
	case []any:
		for _, child := range v {
			if s, ok := findJSONString(child, key); ok {
				return s, true
			}
		}
	}
	return "", false
}

func findJSONBool(node any, key string) (bool, bool) {
	switch v := node.(type) {
	case map[string]any:
		if raw, exists := v[key]; exists {
			if b, ok := raw.(bool); ok {
				return b, true
			}
		}
		for _, child := range v {
			if b, ok := findJSONBool(child, key); ok {
				return b, true
			}
		}
	case []any:
		for _, child := range v {
			if b, ok := findJSONBool(child, key); ok {
				return b, true
			}
		}
	}
	return false, false
}

// ==================== 4. ChatGPT ====================

func checkChatGPT(ctx context.Context, p *probeClients) *UnlockItem {
	region := getTraceLocation(ctx, p.client, "https://chat.openai.com/cdn-cgi/trace")
	if region == "" {
		region = getTraceLocation(ctx, p.client, "https://chatgpt.com/cdn-cgi/trace")
	}

	resp, body, err := doGet(ctx, p.client, "https://api.openai.com/compliance/cookie_requirements", nil)
	if err != nil || resp == nil {
		return newResult(ServiceChatGPT, chatgptName, StatusFailed, region, "")
	}

	lower := strings.ToLower(body)
	if strings.Contains(lower, "unsupported_country") {
		return newResult(ServiceChatGPT, chatgptName, StatusNo, region, "Unsupported Country/Region")
	}
	if resp.StatusCode == http.StatusForbidden {
		return newResult(ServiceChatGPT, chatgptName, StatusNo, region, "HTTP 403")
	}
	if resp.StatusCode >= 200 && resp.StatusCode < 300 {
		return newResult(ServiceChatGPT, chatgptName, StatusYes, region, "")
	}
	return newResult(ServiceChatGPT, chatgptName, StatusFailed, region, fmt.Sprintf("HTTP %d", resp.StatusCode))
}

// ==================== 5. Gemini ====================

func checkGemini(ctx context.Context, p *probeClients) *UnlockItem {
	headers := map[string]string{
		"Cookie": "SOCS=CAI",
	}
	resp, body, err := doGet(ctx, p.client, "https://gemini.google.com", headers)
	if err != nil || resp == nil {
		return newResult(ServiceGemini, geminiName, StatusFailed, "", "")
	}

	const regionMarker = `,2,1,200,"`
	if idx := strings.Index(body, regionMarker); idx >= 0 {
		rest := body[idx+len(regionMarker):]
		if len(rest) >= 3 {
			code := rest[:3]
			if isASCIIUpper(code) {
				if _, blocked := geminiBlockedCodes[code]; blocked {
					return newResult(ServiceGemini, geminiName, StatusNo, code, "")
				}
				return newResult(ServiceGemini, geminiName, StatusYes, code, "")
			}
		}
	}

	// 兜底检查页面可用标志位。
	if strings.Contains(body, "45631641,null,true") {
		return newResult(ServiceGemini, geminiName, StatusYes, "", "")
	}

	return newResult(ServiceGemini, geminiName, StatusFailed, "", fmt.Sprintf("HTTP %d", resp.StatusCode))
}

func isASCIIUpper(s string) bool {
	if s == "" {
		return false
	}
	for i := 0; i < len(s); i++ {
		if s[i] < 'A' || s[i] > 'Z' {
			return false
		}
	}
	return true
}

// ==================== 6. Claude ====================

func checkClaude(ctx context.Context, p *probeClients) *UnlockItem {
	code := strings.ToUpper(strings.TrimSpace(getTraceLocation(ctx, p.client, "https://claude.ai/cdn-cgi/trace")))
	if code == "" {
		return newResult(ServiceClaude, claudeName, StatusFailed, "", "")
	}

	if _, blocked := claudeBlockedCodes[code]; blocked {
		return newResult(ServiceClaude, claudeName, StatusNo, code, "")
	}
	return newResult(ServiceClaude, claudeName, StatusYes, code, "")
}

// ==================== 7. TikTok ====================

func checkTikTok(ctx context.Context, p *probeClients) *UnlockItem {
	status, region, detail := checkTikTokURL(ctx, p.client, "https://www.tiktok.com/cdn-cgi/trace")

	if region == "" || status == StatusFailed {
		fallbackStatus, fallbackRegion, fallbackDetail := checkTikTokURL(ctx, p.client, "https://www.tiktok.com/")
		if status != StatusNo {
			status = fallbackStatus
			detail = fallbackDetail
		}
		if region == "" {
			region = fallbackRegion
		}
	}

	return newResult(ServiceTikTok, tiktokName, status, region, detail)
}

func checkTikTokURL(ctx context.Context, client *http.Client, targetURL string) (UnlockStatus, string, string) {
	resp, body, err := doGet(ctx, client, targetURL, nil)
	if err != nil || resp == nil {
		return StatusFailed, "", ""
	}

	region := ""
	for _, line := range strings.Split(body, "\n") {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "loc=") {
			region = normalizeRegionCode(strings.TrimPrefix(line, "loc="))
			break
		}
	}
	if region == "" {
		region = normalizeRegionCode(extractQuotedField(body, "region"))
	}

	if restrictedStatus, detail, restricted := classifyRestrictedHTTPStatus(resp.StatusCode); restricted {
		return restrictedStatus, region, detail
	}

	lower := strings.ToLower(body)
	blockedTexts := []string{
		"access denied",
		"not available in your region",
		"tiktok is not available",
	}
	for _, text := range blockedTexts {
		if strings.Contains(lower, text) {
			return StatusNo, region, ""
		}
	}
	return StatusYes, region, ""
}

// ==================== 8. Spotify ====================

func checkSpotify(ctx context.Context, p *probeClients) *UnlockItem {
	resp, body, err := doGet(ctx, p.client, "https://www.spotify.com/api/content/v1/country-selector?platform=web&format=json", nil)
	if err != nil || resp == nil {
		return newResult(ServiceSpotify, spotifyName, StatusFailed, "", "")
	}

	region := extractSpotifyRegion(resp.Request.URL, body)

	if restrictedStatus, detail, restricted := classifyRestrictedHTTPStatus(resp.StatusCode); restricted {
		return newResult(ServiceSpotify, spotifyName, restrictedStatus, region, detail)
	}

	if strings.Contains(strings.ToLower(body), "not available in your country") {
		return newResult(ServiceSpotify, spotifyName, StatusNo, region, "")
	}
	return newResult(ServiceSpotify, spotifyName, StatusYes, region, "")
}

func extractSpotifyRegion(finalURL *url.URL, body string) string {
	if finalURL != nil {
		segments := strings.Split(strings.Trim(finalURL.Path, "/"), "/")
		if len(segments) > 0 && segments[0] != "" && segments[0] != "api" {
			if normalized := normalizeRegionCode(segments[0]); normalized != "" {
				return normalized
			}
		}
	}
	if code := extractQuotedField(body, "countryCode"); code != "" {
		return normalizeRegionCode(code)
	}
	return ""
}

// ==================== 9. Bilibili 港澳台 ====================

type bilibiliResponse struct {
	Code int `json:"code"`
}

func checkBilibiliHkMcTw(ctx context.Context, p *probeClients) *UnlockItem {
	resp, body, err := doGet(ctx, p.client, bilibiliHkMcTwURL, nil)
	if err != nil || resp == nil {
		return newResult(ServiceBilibiliHkMcTw, bilibiliHkMcTwName, StatusFailed, "", "")
	}

	var parsed bilibiliResponse
	if err := json.Unmarshal([]byte(body), &parsed); err != nil {
		return newResult(ServiceBilibiliHkMcTw, bilibiliHkMcTwName, StatusFailed, "", "")
	}

	switch parsed.Code {
	case 0:
		return newResult(ServiceBilibiliHkMcTw, bilibiliHkMcTwName, StatusYes, "", "")
	case -10403:
		return newResult(ServiceBilibiliHkMcTw, bilibiliHkMcTwName, StatusNo, "", "")
	default:
		return newResult(ServiceBilibiliHkMcTw, bilibiliHkMcTwName, StatusFailed, "", fmt.Sprintf("Code %d", parsed.Code))
	}
}
