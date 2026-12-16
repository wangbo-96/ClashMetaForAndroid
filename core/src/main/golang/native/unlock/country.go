package unlock

import "strings"

// alpha3ToAlpha2 将部分接口返回的 3 位 ISO 国家/地区码归一化为 2 位码，便于前端统一展示国旗与代码。
var alpha3ToAlpha2 = map[string]string{
	"AFG": "AF", "ALB": "AL", "DZA": "DZ", "ARG": "AR", "ARM": "AM",
	"AUS": "AU", "AUT": "AT", "AZE": "AZ", "BHR": "BH", "BGD": "BD",
	"BLR": "BY", "BEL": "BE", "BRA": "BR", "BGR": "BG", "KHM": "KH",
	"CAN": "CA", "CHL": "CL", "CHN": "CN", "COL": "CO", "HRV": "HR",
	"CUB": "CU", "CYP": "CY", "CZE": "CZ", "DNK": "DK", "EGY": "EG",
	"EST": "EE", "FIN": "FI", "FRA": "FR", "GEO": "GE", "DEU": "DE",
	"GRC": "GR", "HKG": "HK", "HUN": "HU", "ISL": "IS", "IND": "IN",
	"IDN": "ID", "IRN": "IR", "IRQ": "IQ", "IRL": "IE", "ISR": "IL",
	"ITA": "IT", "JPN": "JP", "JOR": "JO", "KAZ": "KZ", "KEN": "KE",
	"KOR": "KR", "PRK": "KP", "KWT": "KW", "LAO": "LA", "LVA": "LV",
	"LBN": "LB", "LTU": "LT", "LUX": "LU", "MAC": "MO", "MYS": "MY",
	"MLT": "MT", "MEX": "MX", "MDA": "MD", "MNG": "MN", "MAR": "MA",
	"MMR": "MM", "NPL": "NP", "NLD": "NL", "NZL": "NZ", "NGA": "NG",
	"NOR": "NO", "OMN": "OM", "PAK": "PK", "PAN": "PA", "PER": "PE",
	"PHL": "PH", "POL": "PL", "PRT": "PT", "QAT": "QA", "ROU": "RO",
	"RUS": "RU", "SAU": "SA", "SRB": "RS", "SGP": "SG", "SVK": "SK",
	"SVN": "SI", "ZAF": "ZA", "ESP": "ES", "LKA": "LK", "SWE": "SE",
	"CHE": "CH", "SYR": "SY", "TWN": "TW", "THA": "TH", "TUR": "TR",
	"UKR": "UA", "ARE": "AE", "GBR": "GB", "USA": "US", "URY": "UY",
	"UZB": "UZ", "VEN": "VE", "VNM": "VN",
}

// normalizeRegionCode 清洗并统一地区码格式（大写、优先转为 2 位 ISO 码）。
func normalizeRegionCode(raw string) string {
	code := strings.TrimSpace(strings.ToUpper(raw))
	if code == "" {
		return ""
	}

	// 处理形如 "US-EN"、"zh-TW" 等带连字符的地区标识。
	if idx := strings.IndexByte(code, '-'); idx > 0 {
		code = code[:idx]
	}

	if len(code) == 3 {
		if alpha2, ok := alpha3ToAlpha2[code]; ok {
			return alpha2
		}
	}

	// 只保留纯英文字母地区码，过滤异常解析结果。
	if len(code) != 2 && len(code) != 3 {
		return ""
	}
	for i := 0; i < len(code); i++ {
		if code[i] < 'A' || code[i] > 'Z' {
			return ""
		}
	}

	return code
}
