package unlock

import (
	"encoding/json"
	"net/url"
	"testing"
)

func TestNormalizeRegionCode(t *testing.T) {
	cases := map[string]string{
		"us":    "US",
		"jp-en": "JP",
		"USA":   "US",
		"HKG":   "HK",
		"TWN":   "TW",
		"  sg ": "SG",
		"123":   "",
		"A":     "",
		"":      "",
	}

	for input, want := range cases {
		if got := normalizeRegionCode(input); got != want {
			t.Errorf("normalizeRegionCode(%q) = %q, want %q", input, got, want)
		}
	}
}

func TestExtractHelpers(t *testing.T) {
	ytHTML := `{"GL":"jp","browseId":"SPunlimited"}<span id="country-code">JP</span>`
	if got := extractYouTubeRegion(ytHTML); got != "JP" {
		t.Fatalf("extractYouTubeRegion = %q, want JP", got)
	}

	u, _ := url.Parse("https://www.spotify.com/sg-en/premium/")
	if got := extractSpotifyRegion(u, `{"countryCode":"us"}`); got != "SG" {
		t.Fatalf("extractSpotifyRegion(url) = %q, want SG", got)
	}

	apiURL, _ := url.Parse("https://www.spotify.com/api/content/v1/country-selector")
	if got := extractSpotifyRegion(apiURL, `{"countryCode":"tw"}`); got != "TW" {
		t.Fatalf("extractSpotifyRegion(body) = %q, want TW", got)
	}

	var parsed any
	rawJSON := `{"data":{"refreshToken":{"activeSession":{"location":{"countryCode":"SG","inSupportedLocation":true}}}}}`
	if err := json.Unmarshal([]byte(rawJSON), &parsed); err != nil {
		t.Fatalf("unmarshal failed: %v", err)
	}
	if code, ok := findJSONString(parsed, "countryCode"); !ok || code != "SG" {
		t.Fatalf("findJSONString = (%q, %v), want (SG, true)", code, ok)
	}
	if supported, ok := findJSONBool(parsed, "inSupportedLocation"); !ok || !supported {
		t.Fatalf("findJSONBool = (%v, %v), want (true, true)", supported, ok)
	}
}

func TestResolveServices(t *testing.T) {
	if got := resolveServices(nil); len(got) != 9 {
		t.Fatalf("resolveServices(nil) len = %d, want 9", len(got))
	}
	single := resolveServices([]string{"netflix", "unknown"})
	if len(single) != 1 || single[0].id != ServiceNetflix {
		t.Fatalf("resolveServices(single) = %+v, want only netflix", single)
	}
}
