extends RefCounted
class_name SpdUiArt
## Atlas helpers from Shattered Pixel Dungeon interface sheets.
## Rects match Java: StatusPane.java (exp bar), Chrome.java (nine-patch).

const STATUS_PANE := "res://assets/ui_spd/status_pane/status_pane.png"
const CHROME_DIR := "res://assets/ui_spd/chrome/"
const CHROME_WINDOW := CHROME_DIR + "window.png"
const CHROME_WINDOW_SILVER := CHROME_DIR + "window_silver.png"
const CHROME_TOAST := CHROME_DIR + "toast.png"
const CHROME_TOAST_TR := CHROME_DIR + "toast_tr.png"
const CHROME_TOAST_TR_HEAVY := CHROME_DIR + "toast_tr_heavy.png"
const CHROME_TOAST_WHITE := CHROME_DIR + "toast_white.png"
const CHROME_RED_BUTTON := CHROME_DIR + "red_button.png"
const CHROME_GREY_BUTTON := CHROME_DIR + "grey_button.png"
const CHROME_TAG := CHROME_DIR + "tag.png"
const CHROME_GEM := CHROME_DIR + "gem.png"
const CHROME_SCROLL := CHROME_DIR + "scroll.png"
const CHROME_TAB_SET := CHROME_DIR + "tab_set.png"
const CHROME_TAB_SELECTED := CHROME_DIR + "tab_selected.png"
const CHROME_TAB_UNSELECTED := CHROME_DIR + "tab_unselected.png"
const CHROME_BLANK := CHROME_DIR + "blank.png"

## Placeable panel styles (ids match Chrome.Type names, snake_case). Display labels for Settings.
const CHROME_STYLE_IDS := [
	"window",
	"window_silver",
	"toast",
	"toast_tr",
	"toast_tr_heavy",
	"toast_white",
	"red_button",
	"grey_button",
	"grey_button_tr",
	"tag",
	"gem",
	"scroll",
	"tab_set",
	"tab_selected",
	"tab_unselected",
	"blank",
]
const CHROME_STYLE_LABELS := [
	"Window (grey)",
	"Window (silver)",
	"Toast",
	"Toast (transparent)",
	"Toast (transparent heavy)",
	"Toast (white)",
	"Red button",
	"Grey button",
	"Grey button (transparent)",
	"Tag",
	"Gem",
	"Scroll",
	"Tab set",
	"Tab selected",
	"Tab unselected",
	"Blank",
]
const CHROME_ORIENTATION_IDS := [
	"normal",
	"flip_h",
	"flip_v",
	"rot_90",
	"rot_180",
	"rot_270",
	"flip_h_rot_90",
	"flip_v_rot_90",
]
const CHROME_ORIENTATION_LABELS := [
	"Normal (0°)",
	"Flip horizontal",
	"Flip vertical",
	"Rotate 90° CW",
	"Rotate 180°",
	"Rotate 270° CW",
	"Flip H + 90° CW",
	"Flip V + 90° CW",
]
const BANNER_BOSS_SLAIN := "res://assets/ui_spd/banners/boss_slain.png"
## 5x 16px icons: Sewers, Prison, Caves, City, Halls (from interfaces/levelicons.png).
const LEVEL_ICONS := "res://assets/ui_spd/levelicons/levelicons.png"
## 4x 16px icons: YouTube, Discord, TikTok, Twitch (from interfaces/socialicons.png).
const SOCIAL_ICONS := "res://assets/ui_spd/socialicons/socialicons.png"
const PIXEL_FONT := "res://assets/fonts/pixel_font.ttf"
const LEVEL_ICON_SIZE := 16
const SOCIAL_ICON_SIZE := 16

## Cached soft HUD font — do not mutate the shared pixel_font import used by marches.
static var _hud_font_cache = null
## Cached oriented/scaled chrome ImageTextures keyed by path|orientation|scale.
static var _chrome_tex_cache: Dictionary = {}

## StatusPane.java large exp: new Image(asset, 0, 121, 128, 7)
const EXP_LARGE := Rect2i(0, 121, 128, 7)
## StatusPane.java compact exp: new Image(asset, 0, 48, 17, 4)
const EXP_COMPACT := Rect2i(0, 48, 17, 4)
## StatusPane.java large HP track (optional track under fill): 0, 103, 128, 9
const HP_LARGE_TRACK := Rect2i(0, 103, 128, 9)

## Exp text color from StatusPane.expText.hardlight(0xFFFFAA)
const EXP_TEXT_COLOR := Color(1.0, 1.0, 170.0 / 255.0, 0.6)


static func _load_tex(path: String) -> Texture2D:
	if not ResourceLoader.exists(path):
		push_warning("SpdUiArt: missing texture %s" % path)
		return null
	return load(path) as Texture2D


static func atlas_region(sheet_path: String, region: Rect2i) -> AtlasTexture:
	var sheet := _load_tex(sheet_path)
	if sheet == null:
		return null
	var at := AtlasTexture.new()
	at.atlas = sheet
	at.region = Rect2(region)
	at.filter_clip = true
	return at


static func exp_fill_texture(compact: bool = false) -> AtlasTexture:
	## StatusPane.java lines 164–165
	return atlas_region(STATUS_PANE, EXP_COMPACT if compact else EXP_LARGE)


static func exp_track_texture() -> AtlasTexture:
	## Use large HP bar strip as a muted track under the exp fill.
	return atlas_region(STATUS_PANE, HP_LARGE_TRACK)


static func chrome_style_id_index(style_id: String) -> int:
	var id := style_id.strip_edges().to_lower()
	for i in range(CHROME_STYLE_IDS.size()):
		if CHROME_STYLE_IDS[i] == id:
			return i
	return 0


static func normalize_chrome_style_id(style_id: String) -> String:
	var idx := chrome_style_id_index(style_id)
	return CHROME_STYLE_IDS[idx]


static func chrome_style_label(style_id: String) -> String:
	var idx := chrome_style_id_index(style_id)
	return CHROME_STYLE_LABELS[idx]


static func chrome_orientation_index(orientation: String) -> int:
	var id := orientation.strip_edges().to_lower()
	for i in range(CHROME_ORIENTATION_IDS.size()):
		if CHROME_ORIENTATION_IDS[i] == id:
			return i
	return 0


static func normalize_chrome_orientation(orientation: String) -> String:
	var idx := chrome_orientation_index(orientation)
	return CHROME_ORIENTATION_IDS[idx]


static func chrome_orientation_label(orientation: String) -> String:
	var idx := chrome_orientation_index(orientation)
	return CHROME_ORIENTATION_LABELS[idx]


static func _transform_chrome_margins(
	ml: int, mt: int, mr: int, mb: int, orientation: String
) -> Array[int]:
	match normalize_chrome_orientation(orientation):
		"flip_h":
			return [mr, mt, ml, mb]
		"flip_v":
			return [ml, mb, mr, mt]
		"rot_90":
			return [mb, ml, mt, mr]
		"rot_180":
			return [mr, mb, ml, mt]
		"rot_270":
			return [mt, mr, mb, ml]
		"flip_h_rot_90":
			return [mb, mr, mt, ml]
		"flip_v_rot_90":
			return [mt, ml, mb, mr]
		_:
			return [ml, mt, mr, mb]


static func _apply_image_orientation(img: Image, orientation: String) -> void:
	match normalize_chrome_orientation(orientation):
		"flip_h":
			img.flip_x()
		"flip_v":
			img.flip_y()
		"rot_90":
			img.rotate_90(CLOCKWISE)
		"rot_180":
			img.rotate_180()
		"rot_270":
			img.rotate_90(COUNTERCLOCKWISE)
		"flip_h_rot_90":
			img.flip_x()
			img.rotate_90(CLOCKWISE)
		"flip_v_rot_90":
			img.flip_y()
			img.rotate_90(CLOCKWISE)


static func chrome_style(
	style_id: String,
	border_scale: float = 1.0,
	tint: Color = Color.WHITE,
	orientation: String = "normal",
	opacity: float = 1.0,
) -> StyleBoxTexture:
	## Margins match Chrome.java NinePatch for each Type (pre-sliced PNGs under ui_spd/chrome/).
	match normalize_chrome_style_id(style_id):
		"window_silver":
			return _style_from_path(
				CHROME_WINDOW_SILVER, 7, 7, 7, 7, 8, 8, 8, 8, border_scale, tint, orientation, opacity
			)
		"toast":
			return chrome_style_toast(border_scale, tint, orientation, opacity)
		"toast_tr", "grey_button_tr":
			return _style_from_path(
				CHROME_TOAST_TR, 4, 4, 4, 4, 6, 4, 6, 4, border_scale, tint, orientation, opacity
			)
		"toast_tr_heavy":
			return _style_from_path(
				CHROME_TOAST_TR_HEAVY, 4, 4, 4, 4, 6, 4, 6, 4, border_scale, tint, orientation, opacity
			)
		"toast_white":
			return _style_from_path(
				CHROME_TOAST_WHITE, 4, 4, 4, 4, 6, 4, 6, 4, border_scale, tint, orientation, opacity
			)
		"red_button":
			return chrome_style_red_button(border_scale, tint, orientation, opacity)
		"grey_button":
			return _style_from_path(
				CHROME_GREY_BUTTON, 2, 2, 2, 2, 5, 4, 5, 4, border_scale, tint, orientation, opacity
			)
		"tag":
			return _style_from_path(
				CHROME_TAG, 3, 3, 3, 3, 4, 4, 4, 4, border_scale, tint, orientation, opacity
			)
		"gem":
			return _style_from_path(
				CHROME_GEM, 13, 13, 13, 13, 14, 14, 14, 14, border_scale, tint, orientation, opacity
			)
		"scroll":
			return _style_from_path(
				CHROME_SCROLL, 5, 11, 5, 11, 5, 11, 5, 11, border_scale, tint, orientation, opacity
			)
		"tab_set":
			return _style_from_path(
				CHROME_TAB_SET, 6, 6, 6, 6, 8, 8, 8, 8, border_scale, tint, orientation, opacity
			)
		"tab_selected":
			return _style_from_path(
				CHROME_TAB_SELECTED, 3, 7, 3, 5, 3, 7, 3, 5, border_scale, tint, orientation, opacity
			)
		"tab_unselected":
			return _style_from_path(
				CHROME_TAB_UNSELECTED, 3, 7, 3, 5, 3, 7, 3, 5, border_scale, tint, orientation, opacity
			)
		"blank":
			return _style_from_path(
				CHROME_BLANK, 0, 0, 0, 0, 0, 0, 0, 0, border_scale, tint, orientation, opacity
			)
		_:
			return chrome_style_window(border_scale, tint, orientation, opacity)


static func chrome_style_window(
	border_scale: float = 1.0,
	tint: Color = Color.WHITE,
	orientation: String = "normal",
	opacity: float = 1.0,
) -> StyleBoxTexture:
	## Chrome.Type.WINDOW — NinePatch(0,0,20,20,6) → sliced asset window.png margin 6
	return _style_from_path(
		CHROME_WINDOW, 6, 6, 6, 6, 8, 8, 8, 8, border_scale, tint, orientation, opacity
	)


static func chrome_style_toast(
	border_scale: float = 1.0,
	tint: Color = Color.WHITE,
	orientation: String = "normal",
	opacity: float = 1.0,
) -> StyleBoxTexture:
	## Chrome.Type.TOAST — margin 4
	return _style_from_path(
		CHROME_TOAST, 4, 4, 4, 4, 6, 4, 6, 4, border_scale, tint, orientation, opacity
	)


static func chrome_style_red_button(
	border_scale: float = 1.0,
	tint: Color = Color.WHITE,
	orientation: String = "normal",
	opacity: float = 1.0,
) -> StyleBoxTexture:
	## Chrome.Type.RED_BUTTON — margin 2 (same as spend_indicator.gd)
	return _style_from_path(
		CHROME_RED_BUTTON, 2, 2, 2, 2, 5, 4, 5, 4, border_scale, tint, orientation, opacity
	)


static func _style_from_path(
	path: String,
	ml: int,
	mt: int,
	mr: int,
	mb: int,
	cl: int,
	ct: int,
	cr: int,
	cb: int,
	border_scale: float = 1.0,
	tint: Color = Color.WHITE,
	orientation: String = "normal",
	opacity: float = 1.0,
) -> StyleBoxTexture:
	var border_s := clampf(border_scale, 0.5, 4.0)
	var orient := normalize_chrome_orientation(orientation)
	var alpha := clampf(opacity, 0.0, 1.0)
	var tex := _load_tex(path)
	var sb := StyleBoxTexture.new()
	if tex:
		var needs_scale := absf(border_s - 1.0) > 0.01
		if orient == "normal" and not needs_scale:
			sb.texture = tex
		else:
			var cache_key := "%s|%s|%.3f" % [path, orient, border_s]
			var cached: Texture2D = _chrome_tex_cache.get(cache_key) as Texture2D
			if cached != null:
				sb.texture = cached
			else:
				var img: Image = tex.get_image()
				if img != null:
					img = img.duplicate()
					if orient != "normal":
						_apply_image_orientation(img, orient)
					if needs_scale:
						var w := maxi(1, int(round(float(img.get_width()) * border_s)))
						var h := maxi(1, int(round(float(img.get_height()) * border_s)))
						img.resize(w, h, Image.INTERPOLATE_NEAREST)
					var built := ImageTexture.create_from_image(img)
					_chrome_tex_cache[cache_key] = built
					sb.texture = built
				else:
					sb.texture = tex
	var tm := _transform_chrome_margins(ml, mt, mr, mb, orient)
	var cm := _transform_chrome_margins(cl, ct, cr, cb, orient)
	sb.texture_margin_left = float(tm[0]) * border_s
	sb.texture_margin_top = float(tm[1]) * border_s
	sb.texture_margin_right = float(tm[2]) * border_s
	sb.texture_margin_bottom = float(tm[3]) * border_s
	sb.content_margin_left = float(cm[0]) * border_s
	sb.content_margin_top = float(cm[1]) * border_s
	sb.content_margin_right = float(cm[2]) * border_s
	sb.content_margin_bottom = float(cm[3]) * border_s
	sb.modulate_color = Color(tint.r, tint.g, tint.b, alpha)
	return sb


static func apply_nearest(tex_rect: TextureRect) -> void:
	if tex_rect:
		tex_rect.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST


static func apply_label_smooth(lab: Label) -> void:
	## Viewport defaults to NEAREST for pixel art; linear filter softens TTF glyphs on Labels.
	if lab:
		lab.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR


static func pixel_font() -> Font:
	if ResourceLoader.exists(PIXEL_FONT):
		return load(PIXEL_FONT) as Font
	return ThemeDB.fallback_font


static func hud_font() -> Font:
	## Same face as pixel_font but with gray antialiasing + oversampling for readable overlay text.
	if _hud_font_cache != null:
		return _hud_font_cache
	if not ResourceLoader.exists(PIXEL_FONT):
		return ThemeDB.fallback_font
	var base := load(PIXEL_FONT) as FontFile
	if base == null:
		return ThemeDB.fallback_font
	var soft: FontFile = base.duplicate() as FontFile
	if soft == null:
		return base
	# Gray antialiasing + light hinting for readable overlay text.
	soft.antialiasing = TextServer.FONT_ANTIALIASING_GRAY
	soft.hinting = TextServer.HINTING_LIGHT
	soft.oversampling = 2.0
	_hud_font_cache = soft
	return soft


static func banner_boss_slain() -> Texture2D:
	return _load_tex(BANNER_BOSS_SLAIN)


static func badge_cell(index: int = 0) -> Texture2D:
	## Prefer pre-sliced badge cells under ui_spd/badges/cells/
	var path := "res://assets/ui_spd/badges/cells/badge_%04d.png" % clampi(index, 0, 127)
	if ResourceLoader.exists(path):
		return load(path) as Texture2D
	return null


static func level_icon_index_for_zone(zone: String) -> int:
	match zone.strip_edges().to_lower():
		"sewers":
			return 0
		"prison":
			return 1
		"caves":
			return 2
		"city":
			return 3
		"halls":
			return 4
		_:
			return -1


static func level_icon_at(sheet_index: int = 0) -> AtlasTexture:
	## Sheet column 0..4 → 16x16 cell from levelicons.png.
	var idx := clampi(sheet_index, 0, 4)
	return atlas_region(
		LEVEL_ICONS, Rect2i(idx * LEVEL_ICON_SIZE, 0, LEVEL_ICON_SIZE, LEVEL_ICON_SIZE)
	)


static func level_icon(level: int = 1) -> AtlasTexture:
	## Bestiary/dungeon level 1..5 → Sewers..Halls icon.
	return level_icon_at(clampi(level, 1, 5) - 1)


static func level_icon_for_zone(zone: String, fallback_level: int = 1) -> AtlasTexture:
	var idx := level_icon_index_for_zone(zone)
	if idx < 0:
		return level_icon(fallback_level)
	return level_icon_at(idx)


static func social_icon_at(sheet_index: int = 0) -> AtlasTexture:
	## Sheet column 0..3 → YouTube, Discord, TikTok, Twitch.
	var idx := clampi(sheet_index, 0, 3)
	return atlas_region(
		SOCIAL_ICONS, Rect2i(idx * SOCIAL_ICON_SIZE, 0, SOCIAL_ICON_SIZE, SOCIAL_ICON_SIZE)
	)


static func social_icon_for_platform(platform: String) -> AtlasTexture:
	match str(platform).to_lower():
		"youtube", "yt":
			return social_icon_at(0)
		"discord":
			return social_icon_at(1)
		"tiktok", "tt":
			return social_icon_at(2)
		"twitch", "tw":
			return social_icon_at(3)
		_:
			return null
