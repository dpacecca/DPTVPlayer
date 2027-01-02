/**
 * "Clean channel names", as DPTVPlayer does it (core's ChannelNameCleanup): keep the two in step.
 *
 *  - a country prefix: "DE|", "UK:" (a colon only after a real country code), "|UK|", "[UK]", "(UK)";
 *  - a channel label that ends in a colon, only at the start: "VIP:", "PRIME:", "NOW:", "TV:"…
 *    ("BBC News" and "PRIME News One" are names, not labels);
 *  - bare quality tags at the END ("CNN FHD", "Sky Sports 1 FPS"), never in the middle or in a word; the
 *    bracketed resolution DPTVServer appends ("[1080p]") is kept.
 *
 * A name that would come out blank (only a prefix or a tag) stays as the server wrote it.
 */

// The ISO 3166-1 alpha-2 codes, plus "UK", which providers write; without "TV" (Tuvalu), which is a label.
const COLON_COUNTRIES = new Set(
  ('AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ BL BM BN BO BQ BR BS BT BV BW BY BZ '
  + 'CA CC CD CF CG CH CI CK CL CM CN CO CR CU CV CW CX CY CZ DE DJ DK DM DO DZ EC EE EG EH ER ES ET FI FJ FK FM FO FR '
  + 'GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT GU GW GY HK HM HN HR HT HU ID IE IL IM IN IO IQ IR IS IT JE JM JO JP '
  + 'KE KG KH KI KM KN KP KR KW KY KZ LA LB LC LI LK LR LS LT LU LV LY MA MC MD ME MF MG MH MK ML MM MN MO MP MQ MR MS MT '
  + 'MU MV MW MX MY MZ NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF PG PH PK PL PM PN PR PS PT PW PY QA RE RO RS RU RW '
  + 'SA SB SC SD SE SG SH SI SJ SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF TG TH TJ TK TL TM TN TO TR TT TW TZ '
  + 'UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS YE YT ZA ZM ZW UK').split(' '),
);

const SEPARATORS = '[\\s|:\\-–—·]*';
const LABELS = 'VIP|PRIME|NOW|TV|CABLE|SPORTS|NEWS|ENTERTAINMENT|MUSIC|KIDS|MOVIES|ADULT|NBA|NFL|NHL|F1|CHAMP|L1|L2|RK|RWS|DSTV|'
  + '(?:CA|US|UK)\\s+(?:EN|FR|ES)';

// What stands for a country in front of a bar or in brackets: the codes above, the ones providers add, and
// "EN". Anything else stays, so the "NEXT |" and "End |" on event channels are kept.
const CODES = [...COLON_COUNTRIES, 'TV', 'EN', 'USA', 'CAN', 'AUS', 'GER', 'FRA', 'ITA', 'ESP'].join('|');
const QUALITY = '4K|8K|UHD|FHD|QHD|HD|SD|HDR|HEVC|H265|H264|2160P|1080P|1080I|720P|576P|480P|FPS';
const BRACKET_TAG = '[\\[(][^\\[\\]()]*[\\])]';

const RULES = [
  // "UK|", "|UK|", "[UK]", "(UK)".
  `^(?:\\|?(?:${CODES})\\s*\\||\\[(?:${CODES})\\]|\\((?:${CODES})\\))${SEPARATORS}`,
  // "VIP: ", stacked ones too.
  `^(?:(?:${LABELS})\\s*:${SEPARATORS})+`,
  // Bare quality tags at the end, or just before a trailing bracketed tag, which stays.
  `(?:${SEPARATORS}(?<![\\p{L}\\p{N}])(?![\\[(])(?:${QUALITY}))+(?:${SEPARATORS}$|(?=${SEPARATORS}${BRACKET_TAG}${SEPARATORS}$))`,
].map((pattern) => new RegExp(pattern, 'giu'));

/** [raw] without a "UK:" country prefix (the bar forms are a rule below). */
function withoutCountryPrefix(raw) {
  const colon = /^([A-Z]{2}):\s*/.exec(raw);
  return colon && COLON_COUNTRIES.has(colon[1]) ? raw.slice(colon[0].length) : raw;
}

/** The cleaned name, or [raw] untouched when no rule applies or the result would be blank. */
export function cleanChannelName(raw) {
  if (typeof raw !== 'string') return raw;
  const cleaned = RULES.reduce((name, rule) => name.replace(rule, ''), withoutCountryPrefix(raw)).trim();
  return !cleaned || cleaned === raw.trim() ? raw : cleaned;
}
