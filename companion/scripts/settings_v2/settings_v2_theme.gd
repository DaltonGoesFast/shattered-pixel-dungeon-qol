extends RefCounted

## Modern dark utility theme & StyleBox factories for Settings Window v2.

const BG_WINDOW := Color(0.078, 0.090, 0.114, 1.0)
const BG_SIDEBAR := Color(0.098, 0.114, 0.145, 1.0)
const BG_CARD := Color(0.110, 0.129, 0.165, 1.0)
const BG_CARD_ALT := Color(0.125, 0.149, 0.192, 1.0)
const BG_INPUT := Color(0.145, 0.173, 0.220, 1.0)
const BG_HOVER := Color(0.180, 0.216, 0.275, 1.0)
const BG_PRESSED := Color(0.220, 0.263, 0.333, 1.0)
const BORDER_SUBTLE := Color(0.196, 0.231, 0.298, 1.0)
const BORDER_FOCUS := Color(0.306, 0.631, 0.953, 1.0)

const ACCENT := Color(0.306, 0.631, 0.953, 1.0)
const ACCENT_BTN := Color(0.169, 0.424, 0.690, 1.0)
const ACCENT_BTN_HOVER := Color(0.212, 0.498, 0.788, 1.0)
const ACCENT_BTN_PRESSED := Color(0.137, 0.349, 0.576, 1.0)

const DANGER_BTN := Color(0.560, 0.200, 0.220, 1.0)
const DANGER_BTN_HOVER := Color(0.680, 0.240, 0.260, 1.0)

const TEXT_PRIMARY := Color(0.914, 0.933, 0.961, 1.0)
const TEXT_MUTED := Color(0.580, 0.635, 0.725, 1.0)
const TEXT_DIRTY := Color(0.918, 0.690, 0.314, 1.0)
const TEXT_SAVED := Color(0.451, 0.808, 0.557, 1.0)

const SEARCH_HIT_BG := Color(0.251, 0.439, 0.678, 0.22)
const SEARCH_HIT_BORDER := Color(0.306, 0.631, 0.953, 0.65)

const ACTION_CARD_BG := Color(0.133, 0.165, 0.224, 1.0)
const ACTION_CARD_BORDER := Color(0.263, 0.478, 0.745, 0.65)


static func _flat(
	bg: Color,
	border: Color = Color.TRANSPARENT,
	border_w: int = 0,
	radius: int = 6,
	pad_h: int = 10,
	pad_v: int = 6
) -> StyleBoxFlat:
	var sb := StyleBoxFlat.new()
	sb.bg_color = bg
	if border_w > 0 and border.a > 0.0:
		sb.border_color = border
		sb.set_border_width_all(border_w)
	sb.set_corner_radius_all(radius)
	sb.content_margin_left = pad_h
	sb.content_margin_right = pad_h
	sb.content_margin_top = pad_v
	sb.content_margin_bottom = pad_v
	return sb


static func card_style() -> StyleBoxFlat:
	return _flat(BG_CARD, BORDER_SUBTLE, 1, 8, 14, 12)


static func action_card_style() -> StyleBoxFlat:
	return _flat(ACTION_CARD_BG, ACTION_CARD_BORDER, 1, 8, 14, 12)


static func sidebar_style() -> StyleBoxFlat:
	return _flat(BG_SIDEBAR, BORDER_SUBTLE, 1, 8, 8, 8)


static func header_style() -> StyleBoxFlat:
	var sb := _flat(BG_CARD, BORDER_SUBTLE, 1, 8, 14, 10)
	return sb


static func footer_style() -> StyleBoxFlat:
	return _flat(BG_SIDEBAR, BORDER_SUBTLE, 1, 8, 12, 8)


static func pill_active_style() -> StyleBoxFlat:
	return _flat(ACCENT_BTN, ACCENT, 1, 5, 12, 5)


static func pill_inactive_style() -> StyleBoxFlat:
	return _flat(BG_INPUT, BORDER_SUBTLE, 1, 5, 12, 5)


static func primary_button_style() -> StyleBoxFlat:
	return _flat(ACCENT_BTN, ACCENT, 1, 6, 14, 7)


static func primary_button_hover_style() -> StyleBoxFlat:
	return _flat(ACCENT_BTN_HOVER, ACCENT, 1, 6, 14, 7)


static func primary_button_pressed_style() -> StyleBoxFlat:
	return _flat(ACCENT_BTN_PRESSED, ACCENT, 1, 6, 14, 7)


static func danger_button_style() -> StyleBoxFlat:
	return _flat(DANGER_BTN, Color(0.80, 0.34, 0.36, 1.0), 1, 6, 12, 6)


static func danger_button_hover_style() -> StyleBoxFlat:
	return _flat(DANGER_BTN_HOVER, Color(0.88, 0.40, 0.42, 1.0), 1, 6, 12, 6)


static func search_hit_style() -> StyleBoxFlat:
	return _flat(SEARCH_HIT_BG, SEARCH_HIT_BORDER, 1, 5, 6, 4)


static func build_theme() -> Theme:
	var t := Theme.new()
	t.default_font_size = 13

	t.set_color("font_color", "Label", TEXT_PRIMARY)
	t.set_color("font_color", "CheckBox", TEXT_PRIMARY)
	t.set_color("font_hover_color", "CheckBox", Color.WHITE)
	t.set_color("font_pressed_color", "CheckBox", TEXT_PRIMARY)
	t.set_color("font_color", "CheckButton", TEXT_PRIMARY)
	t.set_color("font_hover_color", "CheckButton", Color.WHITE)
	t.set_color("font_pressed_color", "CheckButton", TEXT_PRIMARY)

	# Buttons
	var btn_norm := _flat(BG_INPUT, BORDER_SUBTLE, 1, 6, 12, 6)
	var btn_hover := _flat(BG_HOVER, Color(0.30, 0.36, 0.46, 1.0), 1, 6, 12, 6)
	var btn_press := _flat(BG_PRESSED, BORDER_FOCUS, 1, 6, 12, 6)
	var btn_dis := _flat(Color(0.11, 0.13, 0.16, 0.7), BORDER_SUBTLE, 1, 6, 12, 6)
	for cls in ["Button", "OptionButton", "ColorPickerButton"]:
		t.set_stylebox("normal", cls, btn_norm)
		t.set_stylebox("hover", cls, btn_hover)
		t.set_stylebox("pressed", cls, btn_press)
		t.set_stylebox("disabled", cls, btn_dis)
		t.set_stylebox("focus", cls, btn_hover)
		t.set_color("font_color", cls, TEXT_PRIMARY)
		t.set_color("font_hover_color", cls, Color.WHITE)
		t.set_color("font_pressed_color", cls, Color.WHITE)
		t.set_color("font_disabled_color", cls, TEXT_MUTED)

	# CheckBox / CheckButton (clear button-box borders inherited from Button)
	var cb_empty := _flat(Color.TRANSPARENT, Color.TRANSPARENT, 0, 4, 4, 3)
	var cb_hover := _flat(Color(1.0, 1.0, 1.0, 0.04), Color.TRANSPARENT, 0, 4, 4, 3)
	for cb_cls in ["CheckBox", "CheckButton"]:
		t.set_stylebox("normal", cb_cls, cb_empty)
		t.set_stylebox("hover", cb_cls, cb_hover)
		t.set_stylebox("pressed", cb_cls, cb_empty)
		t.set_stylebox("hover_pressed", cb_cls, cb_hover)
		t.set_stylebox("disabled", cb_cls, cb_empty)
		t.set_stylebox("focus", cb_cls, cb_empty)

	# LineEdit & TextEdit
	var inp_norm := _flat(BG_INPUT, BORDER_SUBTLE, 1, 5, 8, 5)
	var inp_focus := _flat(BG_INPUT, BORDER_FOCUS, 1, 5, 8, 5)
	for cls in ["LineEdit", "TextEdit"]:
		t.set_stylebox("normal", cls, inp_norm)
		t.set_stylebox("focus", cls, inp_focus)
		t.set_color("font_color", cls, TEXT_PRIMARY)
		t.set_color("font_placeholder_color", cls, TEXT_MUTED)
		t.set_color("caret_color", cls, ACCENT)

	# Tree (sidebar)
	var tree_bg := _flat(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0, 4, 2)
	var tree_sel := _flat(Color(0.19, 0.34, 0.53, 0.65), ACCENT, 1, 5, 6, 2)
	var tree_sel_nf := _flat(Color(0.19, 0.34, 0.53, 0.45), BORDER_SUBTLE, 1, 5, 6, 2)
	t.set_stylebox("panel", "Tree", tree_bg)
	t.set_stylebox("selected", "Tree", tree_sel)
	t.set_stylebox("selected_focus", "Tree", tree_sel)
	t.set_stylebox("focus", "Tree", tree_bg)
	t.set_color("font_color", "Tree", TEXT_PRIMARY)
	t.set_color("font_selected_color", "Tree", Color.WHITE)
	t.set_constant("v_separation", "Tree", 2)
	t.set_constant("item_margin", "Tree", 12)

	# ItemList (profiles)
	var il_bg := _flat(BG_INPUT, BORDER_SUBTLE, 1, 6, 6, 6)
	t.set_stylebox("panel", "ItemList", il_bg)
	t.set_stylebox("selected", "ItemList", tree_sel)
	t.set_stylebox("selected_focus", "ItemList", tree_sel)
	t.set_color("font_color", "ItemList", TEXT_PRIMARY)
	t.set_color("font_selected_color", "ItemList", Color.WHITE)

	# TabContainer
	var tab_panel := _flat(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0, 0, 6)
	var tab_sel := _flat(BG_CARD_ALT, BORDER_FOCUS, 1, 6, 14, 7)
	var tab_unsel := _flat(BG_SIDEBAR, BORDER_SUBTLE, 1, 6, 14, 7)
	var tab_hov := _flat(BG_HOVER, BORDER_SUBTLE, 1, 6, 14, 7)
	t.set_stylebox("panel", "TabContainer", tab_panel)
	t.set_stylebox("tab_selected", "TabContainer", tab_sel)
	t.set_stylebox("tab_unselected", "TabContainer", tab_unsel)
	t.set_stylebox("tab_hovered", "TabContainer", tab_hov)
	t.set_stylebox("tabbar_background", "TabContainer", _flat(Color.TRANSPARENT, Color.TRANSPARENT, 0, 0, 0, 0))
	t.set_color("font_selected_color", "TabContainer", Color.WHITE)
	t.set_color("font_unselected_color", "TabContainer", TEXT_MUTED)
	t.set_color("font_hovered_color", "TabContainer", TEXT_PRIMARY)
	t.set_constant("side_margin", "TabContainer", 0)

	# HSlider
	var grab_area := _flat(ACCENT, Color.TRANSPARENT, 0, 3, 0, 3)
	var slider_bg := _flat(BG_INPUT, BORDER_SUBTLE, 1, 3, 0, 3)
	t.set_stylebox("slider", "HSlider", slider_bg)
	t.set_stylebox("grabber_area", "HSlider", grab_area)
	t.set_stylebox("grabber_area_highlight", "HSlider", grab_area)

	# HSeparator
	var sep := StyleBoxLine.new()
	sep.color = BORDER_SUBTLE
	sep.thickness = 1
	t.set_stylebox("separator", "HSeparator", sep)

	# ScrollBar subtle polish
	var sb_bg := _flat(Color(0.09, 0.11, 0.14, 0.7), Color.TRANSPARENT, 0, 4, 2, 2)
	var sb_grab := _flat(Color(0.28, 0.33, 0.42, 0.9), Color.TRANSPARENT, 0, 4, 2, 2)
	var sb_grab_h := _flat(Color(0.38, 0.44, 0.55, 1.0), Color.TRANSPARENT, 0, 4, 2, 2)
	for cls in ["VScrollBar", "HScrollBar"]:
		t.set_stylebox("scroll", cls, sb_bg)
		t.set_stylebox("grabber", cls, sb_grab)
		t.set_stylebox("grabber_highlight", cls, sb_grab_h)
		t.set_stylebox("grabber_pressed", cls, sb_grab_h)

	return t
