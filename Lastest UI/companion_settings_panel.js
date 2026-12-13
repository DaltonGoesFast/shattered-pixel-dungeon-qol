/**
 * SPD Companion remote settings panel (F2-like tabs) for points-config.html.
 * Owns #companionPanelRoot. Uses GET/POST /api/companion-settings.
 */
(function (global) {
  'use strict';

  const SCENE_KEYS = [
    'title', 'live_water', 'chrome_boxes', 'id_overlay', 'alerts', 'tip_toasts', 'paid_notices',
    'first_words', 'bestiary', 'summon_march', 'spend_indicator', 'free_promos', 'double_points',
    'nine_challenge_deaths', 'viewer_counts', 'talents',
    'starting_soon',
    'earnings',
  ];
  // Match UiLayoutData.default_scene_show(). Missing keys must not all flip on.
  const SCENE_GATE_DEFAULTS = {
    title: { pause: true, main: false, other: false },
    live_water: { pause: false, main: true, other: true },
    id_overlay: { pause: false, main: true, other: true },
    bestiary: { pause: false, main: true, other: true },
    talents: { pause: false, main: true, other: true },
  };
  const SCENE_GATE_ALL_ON = { pause: true, main: true, other: true };

  function defaultSceneGate(key) {
    const src = SCENE_GATE_DEFAULTS[key] || SCENE_GATE_ALL_ON;
    return { pause: src.pause, main: src.main, other: src.other };
  }
  const CHROME_STYLES = [
    ['window', 'Window (grey)'], ['window_silver', 'Window (silver)'], ['toast', 'Toast'],
    ['toast_tr', 'Toast (transparent)'], ['toast_tr_heavy', 'Toast (transparent heavy)'],
    ['toast_white', 'Toast (white)'], ['red_button', 'Red button'], ['grey_button', 'Grey button'],
    ['grey_button_tr', 'Grey button (transparent)'], ['tag', 'Tag'], ['gem', 'Gem'],
    ['scroll', 'Scroll'], ['tab_set', 'Tab set'], ['tab_selected', 'Tab selected'],
    ['tab_unselected', 'Tab unselected'], ['blank', 'Blank'],
  ];
  const CHROME_ORIENTATIONS = [
    ['normal', 'Normal (0°)'],
    ['flip_h', 'Flip horizontal'],
    ['flip_v', 'Flip vertical'],
    ['rot_90', 'Rotate 90° CW'],
    ['rot_180', 'Rotate 180°'],
    ['rot_270', 'Rotate 270° CW'],
    ['flip_h_rot_90', 'Flip H + 90° CW'],
    ['flip_v_rot_90', 'Flip V + 90° CW'],
  ];
  const CORNERS = [['0', 'Top-left'], ['1', 'Top-right'], ['2', 'Bottom-left'], ['3', 'Bottom-right']];
  const ALIGNS = [['left', 'Left'], ['center', 'Center']];
  const VIEWER_LAYOUTS = [['row', 'Row'], ['stack', 'Stack'], ['total', 'Total']];

  const TABS = [
    { id: 'status', label: 'Status' },
    { id: 'scene_gates', label: 'Scene gates' },
    { id: 'alerts', label: 'Alerts' },
    { id: 'paid', label: 'Paid notices' },
    { id: 'first_words', label: 'Welcome toasts' },
    { id: 'bestiary_hud', label: 'Bestiary HUD' },
    { id: 'earnings', label: 'Earnings' },
    { id: 'audio', label: 'Audio' },
    { id: 'id', label: 'ID overlay' },
    { id: 'corners', label: 'Corners' },
    { id: 'live_water', label: 'Live water' },
    { id: 'safe_network', label: 'Safe network' },
    { id: 'chrome', label: 'Chrome boxes' },
    { id: 'vertical', label: 'Vertical' },
    { id: 'summon', label: 'Summon march' },
    { id: 'advanced', label: 'Advanced' },
  ];

  /** @type {{ path: string, type: string, label: string, min?: number, max?: number, step?: number, options?: string[][], group?: string }[]} */
  function applySectionMarkers(defs) {
    let group = '';
    const out = [];
    (defs || []).forEach((d) => {
      if (d && d.section != null) { group = d.section; return; }
      out.push(Object.assign({}, d, { group }));
    });
    return out;
  }

  function uiFields(prefix, defs) {
    return applySectionMarkers(defs).map((d) => Object.assign({}, d, { path: prefix + d.key }));
  }

  const FIELD_GROUPS = {
    alerts: uiFields('ui.', [
      { section: 'Zone' },
      { key: 'alert_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'alert_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'alert_zone_width_px', type: 'int', label: 'Zone width' },
      { key: 'alert_zone_height_px', type: 'int', label: 'Zone height (0=fill)' },
      { key: 'alert_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { section: 'Look' },
      { key: 'alert_title_font_size_px', type: 'int', label: 'Title font', min: 8, max: 96 },
      { key: 'alert_subtitle_font_size_px', type: 'int', label: 'Subtitle font', min: 8, max: 96 },
      { key: 'alert_chrome_style', type: 'chrome', label: 'Chrome style' },
      { key: 'alert_chrome_scale', type: 'float', label: 'Chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'alert_chrome_color', type: 'color', label: 'Chrome color' },
      { key: 'alert_chrome_orientation', type: 'chrome_orientation', label: 'Chrome orientation' },
      { key: 'alert_chrome_opacity', type: 'float', label: 'Chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { key: 'alert_padding_h_px', type: 'int', label: 'Pad H', min: 0, max: 64 },
      { key: 'alert_padding_v_px', type: 'int', label: 'Pad V', min: 0, max: 64 },
      { key: 'alert_command_icon_size_px', type: 'int', label: 'Icon size', min: 8, max: 256 },
      { key: 'alert_mob_idle_anim_fps', type: 'float', label: 'Mob anim FPS', min: 0.5, max: 30, step: 0.5 },
      { key: 'alert_text_align', type: 'select', label: 'Text align', options: ALIGNS },
      { section: 'Timing' },
      { key: 'alert_queue_max', type: 'int', label: 'Queue max', min: 1, max: 32 },
      { key: 'alert_hold_sec', type: 'float', label: 'Hold (sec)', min: 0.1, max: 30, step: 0.05 },
      { key: 'alert_fade_in_sec', type: 'float', label: 'Fade in', min: 0.05, max: 5, step: 0.05 },
      { key: 'alert_fade_out_sec', type: 'float', label: 'Fade out', min: 0.05, max: 5, step: 0.05 },
      { key: 'alert_hold_sec_when_free', type: 'float', label: 'Hold when free', min: 0.05, max: 10, step: 0.05 },
      { key: 'alert_fade_in_sec_when_free', type: 'float', label: 'Fade in when free', min: 0.05, max: 5, step: 0.05 },
      { key: 'alert_fade_out_sec_when_free', type: 'float', label: 'Fade out when free', min: 0.05, max: 5, step: 0.05 },
      { section: 'Show' },
      { key: 'show_pending_udp_alerts', type: 'bool', label: 'Show pending UDP' },
      { key: 'show_failed_command_alerts', type: 'bool', label: 'Show failed commands' },
      { key: 'show_ping_alerts', type: 'bool', label: 'Show ping alerts' },
      { key: 'hud_status_panel_visible', type: 'bool', label: 'HUD status panel' },
      { section: 'Tips' },
      { key: 'custom_alerts_enabled', type: 'bool', label: 'Enable tip toasts' },
      { key: 'custom_alerts_interval_sec', type: 'float', label: 'Tip rotate interval', min: 5, max: 600, step: 1 },
      { key: 'custom_alerts_hold_sec', type: 'float', label: 'Tip hold (sec)', min: 0.5, max: 30, step: 0.25 },
    ]),
    paid: uiFields('ui.', [
      { section: 'Zone' },
      { key: 'paid_notice_enabled', type: 'bool', label: 'Enabled' },
      { key: 'paid_notice_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'paid_notice_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'paid_notice_zone_width_px', type: 'int', label: 'Zone width' },
      { key: 'paid_notice_zone_height_px', type: 'int', label: 'Zone height' },
      { key: 'paid_notice_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { section: 'Type' },
      { key: 'paid_notice_kind_font_size_px', type: 'int', label: 'Kind font', min: 8, max: 96 },
      { key: 'paid_notice_title_font_size_px', type: 'int', label: 'Title font', min: 8, max: 96 },
      { key: 'paid_notice_body_font_size_px', type: 'int', label: 'Body font', min: 8, max: 96 },
      { key: 'paid_notice_kind_font_color', type: 'color', label: 'Kind color' },
      { key: 'paid_notice_title_font_color', type: 'color', label: 'Title color' },
      { key: 'paid_notice_body_font_color', type: 'color', label: 'Body color' },
      { section: 'Chrome' },
      { key: 'paid_notice_chrome_style', type: 'chrome', label: 'Chrome style' },
      { key: 'paid_notice_chrome_scale', type: 'float', label: 'Chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'paid_notice_chrome_color', type: 'color', label: 'Chrome color' },
      { key: 'paid_notice_chrome_orientation', type: 'chrome_orientation', label: 'Chrome orientation' },
      { key: 'paid_notice_chrome_opacity', type: 'float', label: 'Chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { key: 'paid_notice_padding_h_px', type: 'int', label: 'Pad H' },
      { key: 'paid_notice_padding_v_px', type: 'int', label: 'Pad V' },
      { key: 'paid_notice_line_separation_px', type: 'int', label: 'Line sep' },
      { key: 'paid_notice_text_align', type: 'select', label: 'Align', options: ALIGNS },
      { key: 'paid_notice_text_shadow', type: 'bool', label: 'Text shadow' },
      { key: 'paid_notice_pop_scale', type: 'bool', label: 'Pop scale' },
      { section: 'Timing' },
      { key: 'paid_notice_queue_max', type: 'int', label: 'Queue max', min: 1, max: 32 },
      { key: 'paid_notice_default_ttl_sec', type: 'float', label: 'Hold (sec)', min: 0.5, max: 60, step: 0.25 },
      { key: 'paid_notice_fade_in_sec', type: 'float', label: 'Fade in', min: 0.05, max: 5, step: 0.05 },
      { key: 'paid_notice_fade_out_sec', type: 'float', label: 'Fade out', min: 0.05, max: 5, step: 0.05 },
      { section: 'Events' },
      { key: 'paid_notice_enable_superchat', type: 'bool', label: 'Superchat' },
      { key: 'paid_notice_enable_gifted_membership', type: 'bool', label: 'Gifted membership' },
      { key: 'paid_notice_enable_sub', type: 'bool', label: 'Sub' },
      { key: 'paid_notice_enable_highlight', type: 'bool', label: 'Highlight' },
    ]),
    first_words: uiFields('ui.', [
      { section: 'Zone' },
      { key: 'first_words_enabled', type: 'bool', label: 'Enabled' },
      { key: 'first_words_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'first_words_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'first_words_zone_width_px', type: 'int', label: 'Zone width', min: 64, max: 1920 },
      { key: 'first_words_zone_height_px', type: 'int', label: 'Zone height', min: 0, max: 1080 },
      { key: 'first_words_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { section: 'Look' },
      { key: 'first_words_chrome_style', type: 'chrome', label: 'Chrome style' },
      { key: 'first_words_chrome_scale', type: 'float', label: 'Chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'first_words_chrome_color', type: 'color', label: 'Chrome color' },
      { key: 'first_words_chrome_orientation', type: 'chrome_orientation', label: 'Chrome orientation' },
      { key: 'first_words_chrome_opacity', type: 'float', label: 'Chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { key: 'first_words_font_size_px', type: 'int', label: 'Font size', min: 8, max: 96 },
      { key: 'first_words_font_color', type: 'color', label: 'Font color' },
      { key: 'first_words_padding_h_px', type: 'int', label: 'Pad H', min: 0, max: 64 },
      { key: 'first_words_padding_v_px', type: 'int', label: 'Pad V', min: 0, max: 64 },
      { key: 'first_words_text_align', type: 'select', label: 'Align', options: ALIGNS },
      { key: 'first_words_text_shadow', type: 'bool', label: 'Text shadow' },
      { key: 'first_words_pop_scale', type: 'bool', label: 'Pop scale' },
      { section: 'Timing' },
      { key: 'first_words_queue_max', type: 'int', label: 'Queue max', min: 1, max: 32 },
      { key: 'first_words_default_ttl_sec', type: 'float', label: 'Hold (sec)', min: 0.5, max: 60, step: 0.25 },
      { key: 'first_words_fade_in_sec', type: 'float', label: 'Fade in', min: 0.05, max: 5, step: 0.05 },
      { key: 'first_words_fade_out_sec', type: 'float', label: 'Fade out', min: 0.05, max: 5, step: 0.05 },
    ]),
    bestiary_hud: uiFields('ui.', [
      { section: 'Zone' },
      { key: 'bestiary_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'bestiary_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'bestiary_zone_width_px', type: 'int', label: 'Zone width' },
      { key: 'bestiary_zone_height_px', type: 'int', label: 'Zone height (0=fit)' },
      { key: 'bestiary_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { key: 'bestiary_panel_pad_px', type: 'int', label: 'Panel pad', min: 0, max: 64 },
      { section: 'Scale' },
      { key: 'bestiary_hud_scale', type: 'float', label: 'HUD scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'bestiary_chrome_style', type: 'chrome', label: 'Chrome style' },
      { key: 'bestiary_chrome_scale', type: 'float', label: 'Chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'bestiary_chrome_color', type: 'color', label: 'Chrome color' },
      { key: 'bestiary_chrome_orientation', type: 'chrome_orientation', label: 'Chrome orientation' },
      { key: 'bestiary_chrome_opacity', type: 'float', label: 'Chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { key: 'bestiary_exp_bar_width_px', type: 'int', label: 'Exp bar width', min: 64, max: 1600 },
      { key: 'bestiary_exp_bar_height_scale', type: 'float', label: 'Exp bar height scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'bestiary_use_compact_exp_bar', type: 'bool', label: 'Compact exp bar' },
      { section: 'Text' },
      { key: 'bestiary_header_format', type: 'text', label: 'Header format' },
      { key: 'bestiary_zone_font_size_px', type: 'int', label: 'Zone font', min: 8, max: 96 },
      { key: 'bestiary_chip_font_size_px', type: 'int', label: 'Chip font', min: 8, max: 96 },
      { key: 'bestiary_chip_name_max_chars', type: 'int', label: 'Chip name max', min: 0, max: 32 },
      { key: 'bestiary_hall_name_max_chars', type: 'int', label: 'Hall name max', min: 0, max: 32 },
      { key: 'bestiary_truncate_names', type: 'bool', label: 'Truncate names' },
      { section: 'Chips' },
      { key: 'bestiary_show_xp_text', type: 'bool', label: 'Show XP text' },
      { key: 'bestiary_xp_text_over_bar', type: 'bool', label: 'XP text over bar' },
      { key: 'bestiary_show_sprint_chip', type: 'bool', label: 'Sprint chip' },
      { key: 'bestiary_show_heat_chip', type: 'bool', label: 'Heat chip' },
      { key: 'bestiary_show_hall', type: 'bool', label: 'Hall of fame' },
      { section: 'Colors' },
      { key: 'bestiary_zone_font_color', type: 'color', label: 'Zone color' },
      { key: 'bestiary_xp_font_color', type: 'color', label: 'XP color' },
      { key: 'bestiary_sprint_font_color', type: 'color', label: 'Sprint color' },
      { key: 'bestiary_heat_font_color', type: 'color', label: 'Heat color' },
      { key: 'bestiary_hall_font_color', type: 'color', label: 'Hall color' },
      { key: 'bestiary_banner_font_color', type: 'color', label: 'Banner color' },
      { key: 'bestiary_shatter_pip_claimed_color', type: 'color', label: 'Shatter pip claimed' },
      { key: 'bestiary_shatter_pip_unclaimed_color', type: 'color', label: 'Shatter pip unclaimed' },
      { section: 'Banner' },
      { key: 'bestiary_level_up_banner_sec', type: 'float', label: 'Banner duration', min: 0.5, max: 30, step: 0.25 },
      { key: 'bestiary_level_up_banner_scale', type: 'float', label: 'Banner scale', min: 0.25, max: 8, step: 0.05 },
      { key: 'bestiary_level_up_banner_font_size_px', type: 'int', label: 'Banner font', min: 8, max: 96 },
    ]),
    audio: uiFields('ui.', [
      { key: 'audio_volume', type: 'float', label: 'Master volume (0–1.5)', min: 0, max: 1.5, step: 0.05 },
      { key: 'audio_mute', type: 'bool', label: 'Mute' },
      { key: 'shatter_sfx_enabled', type: 'bool', label: 'Shatter Event SFX' },
    ]),
    id: uiFields('ui.', [
      { section: 'Zone' },
      { key: 'id_overlay_enabled', type: 'bool', label: 'Enabled' },
      { key: 'id_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'id_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'id_zone_width_px', type: 'int', label: 'Zone width' },
      { key: 'id_zone_height_px', type: 'int', label: 'Zone height' },
      { key: 'id_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { section: 'Cells' },
      { key: 'id_cell_width_px', type: 'int', label: 'Cell width' },
      { key: 'id_cell_height_px', type: 'int', label: 'Cell height' },
      { key: 'id_cell_padding_px', type: 'int', label: 'Cell padding' },
      { key: 'id_known_icon_fraction', type: 'float', label: 'Known icon fraction', min: 0.1, max: 1, step: 0.01 },
      { key: 'id_flow_h_separation_px', type: 'int', label: 'Flow H sep' },
      { key: 'id_block_separation_px', type: 'int', label: 'Block sep' },
      { key: 'icon_cell_background_color', type: 'color', label: 'Cell background' },
    ]),
    corners: uiFields('ui.', [
      { section: 'Spend' },
      { key: 'spend_indicator_visible', type: 'bool', label: 'Spend visible' },
      { key: 'spend_indicator_corner', type: 'select', label: 'Spend corner', options: CORNERS },
      { key: 'spend_indicator_margin_x', type: 'int', label: 'Spend margin X' },
      { key: 'spend_indicator_margin_y', type: 'int', label: 'Spend margin Y' },
      { key: 'spend_indicator_padding_h_px', type: 'int', label: 'Spend pad H' },
      { key: 'spend_indicator_padding_v_px', type: 'int', label: 'Spend pad V' },
      { key: 'spend_indicator_font_size_px', type: 'int', label: 'Spend font', min: 8, max: 48 },
      { key: 'spend_indicator_chrome_style', type: 'chrome', label: 'Spend chrome' },
      { key: 'spend_indicator_chrome_scale', type: 'float', label: 'Spend chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'spend_indicator_chrome_color', type: 'color', label: 'Spend chrome color' },
      { key: 'spend_indicator_chrome_orientation', type: 'chrome_orientation', label: 'Spend chrome orientation' },
      { key: 'spend_indicator_chrome_opacity', type: 'float', label: 'Spend chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: 'Free promos' },
      { key: 'free_promos_panel_visible', type: 'bool', label: 'Free promos visible' },
      { key: 'free_promos_corner', type: 'select', label: 'Free corner', options: CORNERS },
      { key: 'free_promos_margin_x', type: 'int', label: 'Free margin X' },
      { key: 'free_promos_margin_y', type: 'int', label: 'Free margin Y' },
      { key: 'free_promos_padding_h_px', type: 'int', label: 'Free pad H' },
      { key: 'free_promos_padding_v_px', type: 'int', label: 'Free pad V' },
      { key: 'free_promos_font_size_px', type: 'int', label: 'Free font', min: 8, max: 36 },
      { key: 'free_promos_max_width_px', type: 'int', label: 'Free max width', min: 160, max: 1600 },
      { key: 'free_promos_chrome_style', type: 'chrome', label: 'Free chrome' },
      { key: 'free_promos_chrome_scale', type: 'float', label: 'Free chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'free_promos_chrome_color', type: 'color', label: 'Free chrome color' },
      { key: 'free_promos_chrome_orientation', type: 'chrome_orientation', label: 'Free chrome orientation' },
      { key: 'free_promos_chrome_opacity', type: 'float', label: 'Free chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: '2×' },
      { key: 'double_points_panel_visible', type: 'bool', label: '2× visible' },
      { key: 'double_points_corner', type: 'select', label: '2× corner', options: CORNERS },
      { key: 'double_points_margin_x', type: 'int', label: '2× margin X' },
      { key: 'double_points_margin_y', type: 'int', label: '2× margin Y' },
      { key: 'double_points_padding_h_px', type: 'int', label: '2× pad H' },
      { key: 'double_points_padding_v_px', type: 'int', label: '2× pad V' },
      { key: 'double_points_font_size_px', type: 'int', label: '2× font', min: 8, max: 48 },
      { key: 'double_points_font_color', type: 'color', label: '2× color' },
      { key: 'double_points_chrome_style', type: 'chrome', label: '2× chrome' },
      { key: 'double_points_chrome_scale', type: 'float', label: '2× chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'double_points_chrome_color', type: 'color', label: '2× chrome color' },
      { key: 'double_points_chrome_orientation', type: 'chrome_orientation', label: '2× chrome orientation' },
      { key: 'double_points_chrome_opacity', type: 'float', label: '2× chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: '9-challenge deaths' },
      { key: 'nine_challenge_deaths_panel_visible', type: 'bool', label: '9c deaths visible' },
      { key: 'nine_challenge_deaths_corner', type: 'select', label: '9c corner', options: CORNERS },
      { key: 'nine_challenge_deaths_margin_x', type: 'int', label: '9c margin X' },
      { key: 'nine_challenge_deaths_margin_y', type: 'int', label: '9c margin Y' },
      { key: 'nine_challenge_deaths_padding_h_px', type: 'int', label: '9c pad H' },
      { key: 'nine_challenge_deaths_padding_v_px', type: 'int', label: '9c pad V' },
      { key: 'nine_challenge_deaths_font_size_px', type: 'int', label: '9c font', min: 8, max: 48 },
      { key: 'nine_challenge_deaths_font_color', type: 'color', label: '9c color' },
      { key: 'nine_challenge_deaths_chrome_style', type: 'chrome', label: '9c chrome' },
      { key: 'nine_challenge_deaths_chrome_scale', type: 'float', label: '9c chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'nine_challenge_deaths_chrome_color', type: 'color', label: '9c chrome color' },
      { key: 'nine_challenge_deaths_chrome_orientation', type: 'chrome_orientation', label: '9c chrome orientation' },
      { key: 'nine_challenge_deaths_chrome_opacity', type: 'float', label: '9c chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: 'Viewer counts' },
      { key: 'viewer_counts_panel_visible', type: 'bool', label: 'Viewer counts visible' },
      { key: 'viewer_counts_show_twitch', type: 'bool', label: 'Show Twitch' },
      { key: 'viewer_counts_show_youtube', type: 'bool', label: 'Show YouTube' },
      { key: 'viewer_counts_show_tiktok', type: 'bool', label: 'Show TikTok' },
      { key: 'viewer_counts_layout_mode', type: 'select', label: 'Layout', options: VIEWER_LAYOUTS },
      { key: 'viewer_counts_show_icons', type: 'bool', label: 'Show platform badges' },
      { key: 'viewer_counts_corner', type: 'select', label: 'Viewers corner', options: CORNERS },
      { key: 'viewer_counts_margin_x', type: 'int', label: 'Viewers margin X' },
      { key: 'viewer_counts_margin_y', type: 'int', label: 'Viewers margin Y' },
      { key: 'viewer_counts_padding_h_px', type: 'int', label: 'Viewers pad H', min: 0, max: 64 },
      { key: 'viewer_counts_padding_v_px', type: 'int', label: 'Viewers pad V', min: 0, max: 64 },
      { key: 'viewer_counts_font_size_px', type: 'int', label: 'Viewers font', min: 8, max: 64 },
      { key: 'viewer_counts_font_color', type: 'color', label: 'Viewers color' },
      { key: 'viewer_counts_chrome_style', type: 'chrome', label: 'Viewers chrome' },
      { key: 'viewer_counts_chrome_scale', type: 'float', label: 'Viewers chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'viewer_counts_chrome_color', type: 'color', label: 'Viewers chrome color' },
      { key: 'viewer_counts_chrome_orientation', type: 'chrome_orientation', label: 'Viewers chrome orientation' },
      { key: 'viewer_counts_chrome_opacity', type: 'float', label: 'Viewers chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: 'Talents' },
      { key: 'talents_overlay_enabled', type: 'bool', label: 'Talents visible' },
      { key: 'talents_corner', type: 'select', label: 'Talents corner', options: CORNERS },
      { key: 'talents_margin_x', type: 'int', label: 'Talents margin X' },
      { key: 'talents_margin_y', type: 'int', label: 'Talents margin Y' },
      { key: 'talents_scale', type: 'float', label: 'Talents scale', min: 0.5, max: 6, step: 0.1 },
      { key: 'talents_h_separation', type: 'int', label: 'Talents H gap', min: 0, max: 32 },
      { key: 'talents_v_separation', type: 'int', label: 'Talents V gap', min: 0, max: 32 },
      { key: 'talents_padding_h_px', type: 'int', label: 'Talents pad H', min: 0, max: 64 },
      { key: 'talents_padding_v_px', type: 'int', label: 'Talents pad V', min: 0, max: 64 },
      { key: 'talents_chrome_style', type: 'chrome', label: 'Talents chrome' },
      { key: 'talents_chrome_scale', type: 'float', label: 'Talents chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'talents_chrome_color', type: 'color', label: 'Talents chrome color' },
      { key: 'talents_chrome_orientation', type: 'chrome_orientation', label: 'Talents chrome orientation' },
      { key: 'talents_chrome_opacity', type: 'float', label: 'Talents chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { section: 'Starting soon' },
      { key: 'starting_soon_visible', type: 'bool', label: 'Starting soon visible' },
      { key: 'starting_soon_x_px', type: 'int', label: 'Soon X' },
      { key: 'starting_soon_y_px', type: 'int', label: 'Soon Y' },
      { key: 'starting_soon_scale', type: 'float', label: 'Soon scale', min: 0.25, max: 12, step: 0.05 },
    ]),
    live_water: uiFields('ui.', [
      { section: 'Size' },
      { key: 'live_water_bottom_bar_px', type: 'int', label: 'Bottom bar height' },
      { key: 'live_water_top_bar_px', type: 'int', label: 'Top bar height' },
      { key: 'live_water_left_strip_px', type: 'int', label: 'Left strip width' },
      { key: 'live_water_left_strip_top_px', type: 'int', label: 'Left strip top inset' },
      { section: 'Fade' },
      { key: 'live_water_gradient_fade_start', type: 'float', label: 'Fade start Y', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_gradient_fade_end', type: 'float', label: 'Fade end Y', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_edge_feather_v_px', type: 'int', label: 'Edge feather V', min: 0, max: 512 },
      { key: 'live_water_top_gradient_fade_start', type: 'float', label: 'Top fade start Y', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_top_gradient_fade_end', type: 'float', label: 'Top fade end Y (black at top)', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_top_edge_feather_v_px', type: 'int', label: 'Top edge feather', min: 0, max: 512 },
      { section: 'Window' },
      { key: 'window_per_pixel_transparency_enabled', type: 'bool', label: 'Transparent window' },
      { key: 'horizontal_chroma_fill_enabled', type: 'bool', label: 'Horizontal chroma fill (pink hole)' },
      { key: 'render_max_fps', type: 'int', label: 'Max FPS (0=uncapped)', min: 0, max: 240 },
    ]),
    safe_network: applySectionMarkers([
      { section: 'OBS' },
      { path: 'network.obs_scene_sync_enabled', type: 'bool', label: 'OBS scene sync' },
      { path: 'network.obs_pause_scene_name', type: 'text', label: 'PAUSE if name contains' },
      { path: 'network.obs_main_scene_name', type: 'text', label: 'MAIN if name contains' },
      { path: 'network.obs_log_program_scene', type: 'bool', label: 'Log program scene' },
      { section: 'Features' },
      { path: 'network.summon_march_enabled', type: 'bool', label: 'Summon march enabled' },
      { path: 'network.summon_march_skip_backlog', type: 'bool', label: 'Skip march backlog' },
      { path: 'network.bestiary_hud_enabled', type: 'bool', label: 'Bestiary HUD enabled' },
      { path: 'network.earnings_enabled', type: 'bool', label: 'Earnings widget enabled' },
    ]),
    earnings: uiFields('ui.', [
      { section: 'Tracking & Goal' },
      { key: 'earnings_goal_cents', type: 'int', label: 'Goal (cents)', min: 0, max: 100000000 },
      { key: 'earnings_track_youtube', type: 'bool', label: 'Track YouTube' },
      { key: 'earnings_track_twitch', type: 'bool', label: 'Track Twitch' },
      { key: 'earnings_yt_membership_cents', type: 'int', label: 'YT membership (cents)', min: 0, max: 100000 },
      { key: 'earnings_tw_sub_t1_cents', type: 'int', label: 'Twitch Tier 1 (cents)', min: 0, max: 100000 },
      { key: 'earnings_tw_sub_t2_cents', type: 'int', label: 'Twitch Tier 2 (cents)', min: 0, max: 100000 },
      { key: 'earnings_tw_sub_t3_cents', type: 'int', label: 'Twitch Tier 3 (cents)', min: 0, max: 100000 },
      { key: 'earnings_tw_sub_prime_cents', type: 'int', label: 'Twitch Prime (cents)', min: 0, max: 100000 },
      { section: 'Header & Text' },
      { key: 'earnings_header_text', type: 'text', label: 'Header text' },
      { key: 'earnings_subtitle_text', type: 'text', label: 'Additional text line' },
      { section: 'Display' },
      { key: 'earnings_show_progress_bar', type: 'bool', label: 'Show progress bar' },
      { key: 'earnings_show_goal_text', type: 'bool', label: 'Show goal text' },
      { key: 'earnings_goal_text_over_bar', type: 'bool', label: 'Goal text over bar' },
      { key: 'earnings_show_platform_breakdown', type: 'bool', label: 'Show YT/TW breakdown' },
      { key: 'earnings_show_top_donors', type: 'bool', label: 'Show top 3 donors' },
      { key: 'earnings_show_donor_amounts', type: 'bool', label: 'Show donor amounts' },
      { key: 'earnings_show_platform_icons', type: 'bool', label: 'Show platform icons' },
      { key: 'earnings_hide_empty_donors', type: 'bool', label: 'Hide empty donors line' },
      { key: 'earnings_donor_name_max_chars', type: 'int', label: 'Donor max chars', min: 0, max: 32 },
      { section: 'Zone & Chrome' },
      { key: 'earnings_zone_x_px', type: 'int', label: 'Zone X' },
      { key: 'earnings_zone_y_px', type: 'int', label: 'Zone Y' },
      { key: 'earnings_zone_width_px', type: 'int', label: 'Zone W', min: 64, max: 1920 },
      { key: 'earnings_zone_height_px', type: 'int', label: 'Zone H (0=auto)', min: 0, max: 1080 },
      { key: 'earnings_zone_bottom_margin_px', type: 'int', label: 'Bottom margin' },
      { key: 'earnings_hud_scale', type: 'float', label: 'HUD scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'earnings_chrome_style', type: 'chrome', label: 'Chrome style' },
      { key: 'earnings_chrome_scale', type: 'float', label: 'Chrome scale', min: 0.5, max: 4, step: 0.05 },
      { key: 'earnings_chrome_color', type: 'color', label: 'Chrome color' },
      { key: 'earnings_chrome_orientation', type: 'chrome_orientation', label: 'Chrome orientation' },
      { key: 'earnings_chrome_opacity', type: 'float', label: 'Chrome opacity', min: 0, max: 1, step: 0.05, defaultValue: 1 },
      { key: 'earnings_padding_h_px', type: 'int', label: 'Pad H', min: 0, max: 64 },
      { key: 'earnings_padding_v_px', type: 'int', label: 'Pad V', min: 0, max: 64 },
      { key: 'earnings_line_separation_px', type: 'int', label: 'Line sep', min: 0, max: 48 },
      { key: 'earnings_text_align', type: 'select', label: 'Align', options: ALIGNS },
      { key: 'earnings_text_shadow', type: 'bool', label: 'Text shadow' },
      { section: 'Bar & Typography' },
      { key: 'earnings_bar_height_px', type: 'int', label: 'Bar height (px)', min: 4, max: 64 },
      { key: 'earnings_use_spd_bar_art', type: 'bool', label: 'Use SPD exp bar art' },
      { key: 'earnings_bar_fill_color', type: 'color', label: 'Bar fill color' },
      { key: 'earnings_bar_track_color', type: 'color', label: 'Bar track color' },
      { key: 'earnings_header_font_size_px', type: 'int', label: 'Header font', min: 8, max: 96 },
      { key: 'earnings_header_font_color', type: 'color', label: 'Header color' },
      { key: 'earnings_subtitle_font_size_px', type: 'int', label: 'Additional text font', min: 8, max: 96 },
      { key: 'earnings_subtitle_font_color', type: 'color', label: 'Additional text color' },
      { key: 'earnings_goal_font_size_px', type: 'int', label: 'Goal font', min: 8, max: 96 },
      { key: 'earnings_goal_font_color', type: 'color', label: 'Goal color' },
      { key: 'earnings_donors_font_size_px', type: 'int', label: 'Donors font', min: 8, max: 96 },
      { key: 'earnings_donors_font_color', type: 'color', label: 'Donors color' },
    ]),
    vertical_zones: uiFields('ui_vertical.', [
      { section: 'Visible' },
      { key: 'vertical_window_enabled', type: 'bool', label: 'Vertical window enabled' },
      { key: 'show_live_water', type: 'bool', label: 'Show live water' },
      { key: 'show_title', type: 'bool', label: 'Show title' },
      { key: 'show_chrome_boxes', type: 'bool', label: 'Show chrome boxes' },
      { key: 'show_id_overlay', type: 'bool', label: 'Show ID' },
      { key: 'show_alerts', type: 'bool', label: 'Show alerts' },
      { key: 'show_tip_toasts', type: 'bool', label: 'Show tip toasts' },
      { key: 'show_paid_notices', type: 'bool', label: 'Show paid' },
      { key: 'show_first_words', type: 'bool', label: 'Show first words' },
      { key: 'show_bestiary', type: 'bool', label: 'Show bestiary' },
      { key: 'show_summon_march', type: 'bool', label: 'Show summon march' },
      { key: 'show_spend_indicator', type: 'bool', label: 'Show spend' },
      { key: 'show_free_promos', type: 'bool', label: 'Show free promos' },
      { key: 'show_double_points', type: 'bool', label: 'Show 2×' },
      { key: 'show_nine_challenge_deaths', type: 'bool', label: 'Show 9c deaths' },
      { key: 'show_viewer_counts', type: 'bool', label: 'Show viewer counts' },
      { key: 'show_talents', type: 'bool', label: 'Show talents' },
      { key: 'show_starting_soon', type: 'bool', label: 'Show starting soon' },
      { key: 'show_earnings', type: 'bool', label: 'Show earnings' },
      { key: 'hide_spend_when_off', type: 'bool', label: 'Hide spend when off' },
      { section: 'Alert zone' },
      { key: 'alert_zone_x_px', type: 'int', label: 'Alert X' },
      { key: 'alert_zone_y_px', type: 'int', label: 'Alert Y' },
      { key: 'alert_zone_width_px', type: 'int', label: 'Alert W' },
      { key: 'alert_zone_height_px', type: 'int', label: 'Alert H' },
      { key: 'alert_zone_bottom_margin_px', type: 'int', label: 'Alert bottom margin' },
      { section: 'ID zone' },
      { key: 'id_zone_x_px', type: 'int', label: 'ID X' },
      { key: 'id_zone_y_px', type: 'int', label: 'ID Y' },
      { key: 'id_zone_width_px', type: 'int', label: 'ID W' },
      { key: 'id_zone_height_px', type: 'int', label: 'ID H' },
      { key: 'id_zone_bottom_margin_px', type: 'int', label: 'ID bottom margin' },
      { section: 'Bestiary zone' },
      { key: 'bestiary_zone_x_px', type: 'int', label: 'Bestiary X' },
      { key: 'bestiary_zone_y_px', type: 'int', label: 'Bestiary Y' },
      { key: 'bestiary_zone_width_px', type: 'int', label: 'Bestiary W' },
      { key: 'bestiary_zone_height_px', type: 'int', label: 'Bestiary H' },
      { key: 'bestiary_zone_bottom_margin_px', type: 'int', label: 'Bestiary bottom margin' },
      { section: 'Paid zone' },
      { key: 'paid_notice_zone_x_px', type: 'int', label: 'Paid X' },
      { key: 'paid_notice_zone_y_px', type: 'int', label: 'Paid Y' },
      { key: 'paid_notice_zone_width_px', type: 'int', label: 'Paid W' },
      { key: 'paid_notice_zone_height_px', type: 'int', label: 'Paid H' },
      { key: 'paid_notice_zone_bottom_margin_px', type: 'int', label: 'Paid bottom margin' },
      { section: 'First Words zone' },
      { key: 'first_words_zone_x_px', type: 'int', label: 'First Words X' },
      { key: 'first_words_zone_y_px', type: 'int', label: 'First Words Y' },
      { key: 'first_words_zone_width_px', type: 'int', label: 'First Words W' },
      { key: 'first_words_zone_height_px', type: 'int', label: 'First Words H' },
      { key: 'first_words_zone_bottom_margin_px', type: 'int', label: 'First Words bottom margin' },
      { section: 'Earnings zone' },
      { key: 'earnings_zone_x_px', type: 'int', label: 'Earnings X' },
      { key: 'earnings_zone_y_px', type: 'int', label: 'Earnings Y' },
      { key: 'earnings_zone_width_px', type: 'int', label: 'Earnings W' },
      { key: 'earnings_zone_height_px', type: 'int', label: 'Earnings H' },
      { key: 'earnings_zone_bottom_margin_px', type: 'int', label: 'Earnings bottom margin' },
      { section: 'Water' },
      { key: 'live_water_bottom_bar_px', type: 'int', label: 'Water bottom bar' },
      { key: 'live_water_top_bar_px', type: 'int', label: 'Water top bar' },
      { key: 'live_water_left_strip_px', type: 'int', label: 'Water left strip' },
      { key: 'live_water_left_strip_top_px', type: 'int', label: 'Water left top' },
      { key: 'live_water_gradient_fade_start', type: 'float', label: 'Water fade start', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_gradient_fade_end', type: 'float', label: 'Water fade end', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_edge_feather_v_px', type: 'int', label: 'Water feather' },
      { key: 'live_water_top_gradient_fade_start', type: 'float', label: 'Water top fade start', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_top_gradient_fade_end', type: 'float', label: 'Water top fade end', min: 0, max: 1, step: 0.01 },
      { key: 'live_water_top_edge_feather_v_px', type: 'int', label: 'Water top feather' },
      { section: 'Corners' },
      { key: 'spend_indicator_corner', type: 'select', label: 'Spend corner', options: CORNERS },
      { key: 'spend_indicator_margin_x', type: 'int', label: 'Spend margin X' },
      { key: 'spend_indicator_margin_y', type: 'int', label: 'Spend margin Y' },
      { key: 'free_promos_corner', type: 'select', label: 'Free corner', options: CORNERS },
      { key: 'free_promos_margin_x', type: 'int', label: 'Free margin X' },
      { key: 'free_promos_margin_y', type: 'int', label: 'Free margin Y' },
      { key: 'double_points_corner', type: 'select', label: '2× corner', options: CORNERS },
      { key: 'double_points_margin_x', type: 'int', label: '2× margin X' },
      { key: 'double_points_margin_y', type: 'int', label: '2× margin Y' },
      { key: 'nine_challenge_deaths_corner', type: 'select', label: '9c corner', options: CORNERS },
      { key: 'nine_challenge_deaths_margin_x', type: 'int', label: '9c margin X' },
      { key: 'nine_challenge_deaths_margin_y', type: 'int', label: '9c margin Y' },
      { key: 'viewer_counts_corner', type: 'select', label: 'Viewers corner', options: CORNERS },
      { key: 'viewer_counts_margin_x', type: 'int', label: 'Viewers margin X' },
      { key: 'viewer_counts_margin_y', type: 'int', label: 'Viewers margin Y' },
      { key: 'talents_corner', type: 'select', label: 'Talents corner', options: CORNERS },
      { key: 'talents_margin_x', type: 'int', label: 'Talents margin X' },
      { key: 'talents_margin_y', type: 'int', label: 'Talents margin Y' },
      { key: 'starting_soon_x_px', type: 'int', label: 'Soon X' },
      { key: 'starting_soon_y_px', type: 'int', label: 'Soon Y' },
      { key: 'starting_soon_scale', type: 'float', label: 'Soon scale', min: 0.25, max: 12, step: 0.05 },
    ]),
    summon: uiFields('ui.', [
      { section: 'March' },
      { key: 'summon_march_duration_sec', type: 'float', label: 'Duration (sec)', min: 1, max: 60, step: 0.5 },
      { key: 'summon_march_max_concurrent', type: 'int', label: 'Max concurrent', min: 1, max: 32 },
      { key: 'summon_march_lane_y_min_fraction', type: 'float', label: 'Lane Y min', min: 0.05, max: 0.95, step: 0.01 },
      { key: 'summon_march_lane_y_max_fraction', type: 'float', label: 'Lane Y max', min: 0.05, max: 0.95, step: 0.01 },
      { key: 'summon_march_lane_spacing_px', type: 'int', label: 'Lane spacing' },
      { key: 'summon_march_edge_margin_px', type: 'int', label: 'Edge margin' },
      { key: 'summon_march_mob_fps', type: 'float', label: 'Mob FPS', min: 1, max: 24, step: 0.5 },
      { key: 'summon_march_sprite_size_px', type: 'int', label: 'Sprite size', min: 16, max: 256 },
      { section: 'Labels' },
      { key: 'summon_march_show_username', type: 'bool', label: 'Show username' },
      { key: 'summon_march_username_centered', type: 'bool', label: 'Username centered' },
      { key: 'summon_march_show_monster_name', type: 'bool', label: 'Show monster name' },
      { key: 'summon_march_username_font_size_px', type: 'int', label: 'Username font', min: 8, max: 96 },
      { key: 'summon_march_monster_font_size_px', type: 'int', label: 'Monster font', min: 8, max: 96 },
      { key: 'summon_march_username_color', type: 'color', label: 'Username color' },
      { key: 'summon_march_monster_color', type: 'color', label: 'Monster color' },
      { key: 'summon_march_username_offset_x', type: 'int', label: 'Username offset X' },
      { key: 'summon_march_username_offset_y', type: 'int', label: 'Username offset Y' },
      { key: 'summon_march_monster_offset_x', type: 'int', label: 'Monster offset X' },
      { key: 'summon_march_monster_offset_y', type: 'int', label: 'Monster offset Y' },
      { section: 'Crowned' },
      { key: 'summon_crowned_sprite_scale', type: 'float', label: 'Crowned scale', min: 0.5, max: 3, step: 0.01 },
      { key: 'summon_crowned_mob_modulate', type: 'color', label: 'Crowned modulate' },
      { key: 'summon_crowned_show_glow', type: 'bool', label: 'Show glow' },
      { key: 'summon_crowned_glow_rays', type: 'int', label: 'Glow rays', min: 0, max: 24 },
      { key: 'summon_crowned_glow_spin_deg', type: 'float', label: 'Glow spin deg' },
      { key: 'summon_crowned_glow_radius_scale', type: 'float', label: 'Glow radius scale', min: 0.1, max: 4, step: 0.05 },
      { key: 'summon_crowned_show_crown', type: 'bool', label: 'Show crown' },
      { key: 'summon_crowned_crown_scale', type: 'float', label: 'Crown scale', min: 0.1, max: 3, step: 0.05 },
      { key: 'summon_crowned_crown_offset_y', type: 'float', label: 'Crown offset Y', step: 0.01 },
      { key: 'summon_crowned_crown_modulate', type: 'color', label: 'Crown modulate' },
      { key: 'summon_crowned_username_color', type: 'color', label: 'Crowned username color' },
      { key: 'summon_crowned_username_font_size_px', type: 'int', label: 'Crowned username font (0=same)', min: 0, max: 96 },
      { key: 'summon_crowned_show_star_prefix', type: 'bool', label: 'Star prefix' },
    ]),
  };

  let _root = null;
  let _settings = { network: {}, ui: {}, ui_vertical: {} };
  let _doc = { revision: 0, updated_at: 0, source: '', settings: {} };
  let _dirty = false;
  let _activeTab = 'status';
  let _chromeProfile = 'main'; // main | vertical
  let _chromeIndex = 0;
  let _tipIndex = 0;
  let _suppressDirty = false;
  let _msg = null;
  let _log = null;
  let _onDirty = null;

  function pathGet(obj, path) {
    const parts = path.split('.');
    let cur = obj;
    for (const p of parts) {
      if (cur == null || typeof cur !== 'object') return undefined;
      cur = cur[p];
    }
    return cur;
  }

  function pathSet(obj, path, value) {
    const parts = path.split('.');
    let cur = obj;
    for (let i = 0; i < parts.length - 1; i++) {
      const p = parts[i];
      if (!cur[p] || typeof cur[p] !== 'object') cur[p] = {};
      cur = cur[p];
    }
    cur[parts[parts.length - 1]] = value;
  }

  function colorToHex(v, fallback) {
    if (typeof v === 'string' && /^#?[0-9a-fA-F]{6,8}$/.test(v.trim())) {
      const s = v.trim();
      return s.startsWith('#') ? s.slice(0, 7) : '#' + s.slice(0, 6);
    }
    return fallback || '#ffffff';
  }

  function markDirty() {
    if (_suppressDirty) return;
    _dirty = true;
    updateFooter();
  }

  function clearDirty() {
    _dirty = false;
    updateFooter();
  }

  function updateFooter() {
    const dirtyEl = _root?.querySelector('[data-comp-dirty]');
    const revEl = _root?.querySelector('[data-comp-rev]');
    if (dirtyEl) dirtyEl.textContent = _dirty ? 'Unsaved changes' : 'Saved';
    if (dirtyEl) dirtyEl.classList.toggle('companion-dirty', _dirty);
    if (_onDirty) {
      try { _onDirty(_dirty); } catch (_) {}
    }
    if (revEl) {
      const src = _doc.source ? ' · ' + _doc.source : '';
      let when = '';
      if (_doc.updated_at) {
        try { when = ' · ' + new Date(_doc.updated_at * 1000).toLocaleString(); } catch (_) {}
      }
      revEl.textContent = 'Rev ' + (_doc.revision ?? 0) + src + when;
    }
  }

  function fieldId(path) {
    return 'comp_f_' + path.replace(/\./g, '_');
  }

  function renderField(f) {
    const id = fieldId(f.path);
    const row = document.createElement('div');
    row.className = 'row companion-field-row companion-field-' + f.type;
    const lab = document.createElement('label');
    lab.htmlFor = id;
    lab.textContent = f.label;
    let input;
    if (f.type === 'bool') {
      input = document.createElement('input');
      input.type = 'checkbox';
      input.id = id;
    } else if (f.type === 'chrome' || f.type === 'chrome_orientation' || f.type === 'select') {
      input = document.createElement('select');
      input.id = id;
      const opts = f.type === 'chrome'
        ? CHROME_STYLES
        : (f.type === 'chrome_orientation' ? CHROME_ORIENTATIONS : (f.options || []));
      opts.forEach(([val, label]) => {
        const o = document.createElement('option');
        o.value = val;
        o.textContent = label;
        input.appendChild(o);
      });
    } else if (f.type === 'color') {
      input = document.createElement('input');
      input.type = 'color';
      input.id = id;
    } else if (f.type === 'text') {
      input = document.createElement('input');
      input.type = 'text';
      input.id = id;
    } else {
      input = document.createElement('input');
      input.type = 'number';
      input.id = id;
      if (f.min != null) input.min = f.min;
      if (f.max != null) input.max = f.max;
      if (f.step != null) input.step = f.step;
      else input.step = f.type === 'float' ? 'any' : '1';
    }
    input.dataset.compPath = f.path;
    input.dataset.compType = f.type;
    input.addEventListener('input', markDirty);
    input.addEventListener('change', markDirty);
    if (f.type === 'bool') {
      lab.textContent = '';
      lab.appendChild(input);
      lab.appendChild(document.createTextNode(' ' + f.label));
      row.appendChild(lab);
    } else {
      row.appendChild(lab);
      row.appendChild(input);
    }
    return row;
  }

  function appendFields(host, fields) {
    const list = fields || [];
    let i = 0;
    while (i < list.length) {
      const g = list[i].group || '';
      const chunk = [];
      while (i < list.length && (list[i].group || '') === g) chunk.push(list[i++]);
      const wrap = document.createElement('div');
      wrap.className = 'companion-group';
      if (g) {
        const h = document.createElement('h4');
        h.className = 'companion-group-title';
        h.textContent = g;
        wrap.appendChild(h);
      }
      const nums = chunk.filter((f) => f.type !== 'bool');
      const bools = chunk.filter((f) => f.type === 'bool');
      if (nums.length) {
        const grid = document.createElement('div');
        grid.className = 'companion-fields';
        nums.forEach((f) => grid.appendChild(renderField(f)));
        wrap.appendChild(grid);
      }
      if (bools.length) {
        const checks = document.createElement('div');
        checks.className = 'companion-checks';
        bools.forEach((f) => checks.appendChild(renderField(f)));
        wrap.appendChild(checks);
      }
      host.appendChild(wrap);
    }
  }

  function fillField(f) {
    const el = document.getElementById(fieldId(f.path));
    if (!el) return;
    const v = pathGet(_settings, f.path);
    if (f.type === 'bool') {
      el.checked = !!v;
    } else if (f.type === 'color') {
      el.value = colorToHex(v, '#ffffff');
    } else if (f.type === 'chrome' || f.type === 'chrome_orientation' || f.type === 'select') {
      if (f.type === 'chrome' && v === '') {
        // Only talents uses an empty style for "no frame". Other panels mean window.
        el.value = f.path === 'ui.talents_chrome_style' ? 'blank' : 'window';
      } else {
        el.value = v != null ? String(v) : (el.options[0]?.value || '');
      }
    } else if (v != null && v !== '') {
      el.value = v;
    }
  }

  function collectField(f) {
    const el = document.getElementById(fieldId(f.path));
    if (!el) return;
    let val;
    if (f.type === 'bool') val = !!el.checked;
    else if (f.type === 'int') {
      const n = parseInt(el.value, 10);
      val = Number.isFinite(n) ? n : 0;
      if (f.min != null) val = Math.max(f.min, val);
      if (f.max != null) val = Math.min(f.max, val);
    } else if (f.type === 'float') {
      const n = parseFloat(el.value);
      const fallback = f.defaultValue != null ? f.defaultValue : 0;
      val = Number.isFinite(n) ? n : fallback;
      if (f.min != null) val = Math.max(f.min, val);
      if (f.max != null) val = Math.min(f.max, val);
    } else if (f.type === 'color') {
      val = el.value || '#ffffff';
    } else {
      val = el.value;
    }
    pathSet(_settings, f.path, val);
  }

  function fillSceneGates(hostId, sceneShow) {
    const host = document.getElementById(hostId);
    if (!host) return;
    host.innerHTML = '';
    const ss = sceneShow && typeof sceneShow === 'object' ? sceneShow : {};
    SCENE_KEYS.forEach((key) => {
      const e = ss[key] || defaultSceneGate(key);
      const row = document.createElement('div');
      row.className = 'row companion-gate-row';
      row.dataset.sgKey = key;
      row.innerHTML =
        '<label class="companion-gate-name">' + key + '</label>' +
        '<label><input type="checkbox" data-sg="pause"' + (e.pause ? ' checked' : '') + '> pause</label>' +
        '<label><input type="checkbox" data-sg="main"' + (e.main ? ' checked' : '') + '> main</label>' +
        '<label><input type="checkbox" data-sg="other"' + (e.other ? ' checked' : '') + '> other</label>';
      row.querySelectorAll('input').forEach((inp) => {
        inp.addEventListener('change', markDirty);
      });
      host.appendChild(row);
    });
  }

  function collectSceneGates(hostId) {
    const out = {};
    document.querySelectorAll('#' + hostId + ' .row[data-sg-key]').forEach((row) => {
      out[row.dataset.sgKey] = {
        pause: !!row.querySelector('[data-sg="pause"]')?.checked,
        main: !!row.querySelector('[data-sg="main"]')?.checked,
        other: !!row.querySelector('[data-sg="other"]')?.checked,
      };
    });
    return out;
  }

  function chromeBoxesArr() {
    if (_chromeProfile === 'vertical') {
      if (!_settings.ui_vertical) _settings.ui_vertical = {};
      if (!Array.isArray(_settings.ui_vertical.chrome_boxes)) _settings.ui_vertical.chrome_boxes = [];
      return _settings.ui_vertical.chrome_boxes;
    }
    if (!_settings.ui) _settings.ui = {};
    if (!Array.isArray(_settings.ui.chrome_boxes)) _settings.ui.chrome_boxes = [];
    return _settings.ui.chrome_boxes;
  }

  function defaultChromeBox(i) {
    return {
      id: 'cb_html_' + Date.now() + '_' + i,
      name: 'Box ' + i,
      enabled: true,
      style: 'window',
      zone_x_px: 40,
      zone_y_px: 40,
      zone_width_px: 320,
      zone_height_px: 180,
      zone_bottom_margin_px: 0,
      chrome_scale: 1,
      chrome_color: '#ffffff',
      chrome_orientation: 'normal',
      chrome_opacity: 1,
      show_on_pause: false,
      show_on_main: true,
      show_on_other: true,
      header_text: '',
      body_text: '',
      header_font_size_px: 18,
      body_font_size_px: 14,
      header_font_color: '#ffff45',
      body_font_color: '#f2ebe0',
      text_align: 'left',
      text_shadow: true,
      padding_h_px: 14,
      padding_v_px: 10,
      line_separation_px: 6,
    };
  }

  function customAlertsArr() {
    if (!_settings.ui) _settings.ui = {};
    if (!Array.isArray(_settings.ui.custom_alerts)) _settings.ui.custom_alerts = [];
    return _settings.ui.custom_alerts;
  }

  function defaultCustomAlert(i) {
    return {
      title: 'Tip ' + i,
      subtitle: '',
      enabled: true,
    };
  }

  function refreshTipEditor() {
    const tips = customAlertsArr();
    const pick = document.getElementById('comp_tip_pick');
    const editor = document.getElementById('comp_tip_editor');
    if (!pick || !editor) return;
    pick.innerHTML = '';
    tips.forEach((t, i) => {
      const o = document.createElement('option');
      o.value = String(i);
      o.textContent = (t.title || ('Tip ' + (i + 1))) + (t.enabled === false ? ' (off)' : '');
      pick.appendChild(o);
    });
    if (!tips.length) {
      editor.innerHTML = '<p class="sub">No tips. Click Add.</p>';
      return;
    }
    if (_tipIndex >= tips.length) _tipIndex = tips.length - 1;
    pick.value = String(_tipIndex);
    const t = Object.assign(defaultCustomAlert(_tipIndex + 1), tips[_tipIndex] || {});
    editor.innerHTML = '';
    [
      ['enabled', 'bool', 'Enabled'],
      ['title', 'text', 'Title'],
      ['subtitle', 'text', 'Subtitle'],
    ].forEach(([key, type, label]) => {
      const fake = { path: 'tip.' + key, type, label };
      const el = renderField(fake);
      const inp = el.querySelector('input, select, textarea');
      if (!inp) return;
      if (type === 'bool') inp.checked = !!t[key];
      else       inp.value = t[key] == null ? '' : String(t[key]);
      editor.appendChild(el);
    });
  }

  function commitTipEditor() {
    const tips = customAlertsArr();
    if (!tips.length || _tipIndex < 0 || _tipIndex >= tips.length) return;
    const t = Object.assign(defaultCustomAlert(_tipIndex + 1), tips[_tipIndex]);
    document.querySelectorAll('#comp_tip_editor [data-comp-path]').forEach((el) => {
      const path = el.getAttribute('data-comp-path') || '';
      const key = path.replace(/^tip\./, '');
      if (!key) return;
      if (el.type === 'checkbox') t[key] = !!el.checked;
      else t[key] = el.value;
    });
    tips[_tipIndex] = t;
  }

  function refreshChromeEditor() {
    const boxes = chromeBoxesArr();
    const pick = document.getElementById('comp_chrome_pick');
    const editor = document.getElementById('comp_chrome_editor');
    if (!pick || !editor) return;
    pick.innerHTML = '';
    boxes.forEach((b, i) => {
      const o = document.createElement('option');
      o.value = String(i);
      o.textContent = (b.name || ('Box ' + (i + 1))) + (b.enabled === false ? ' (off)' : '');
      pick.appendChild(o);
    });
    if (!boxes.length) {
      editor.innerHTML = '<p class="sub">No chrome boxes. Click Add.</p>';
      return;
    }
    if (_chromeIndex >= boxes.length) _chromeIndex = boxes.length - 1;
    pick.value = String(_chromeIndex);
    const b = Object.assign(defaultChromeBox(_chromeIndex + 1), boxes[_chromeIndex] || {});
    editor.innerHTML = '';
    const fields = [
      ['name', 'text', 'Name'],
      ['enabled', 'bool', 'Enabled'],
      ['style', 'chrome', 'Style'],
      ['zone_x_px', 'int', 'Zone X'],
      ['zone_y_px', 'int', 'Zone Y'],
      ['zone_width_px', 'int', 'Zone W'],
      ['zone_height_px', 'int', 'Zone H'],
      ['zone_bottom_margin_px', 'int', 'Bottom margin'],
      ['chrome_scale', 'float', 'Chrome scale', { min: 0.5, max: 4, step: 0.05 }],
      ['chrome_color', 'color', 'Chrome color'],
      ['chrome_orientation', 'chrome_orientation', 'Chrome orientation'],
      ['chrome_opacity', 'float', 'Chrome opacity', { min: 0, max: 1, step: 0.05 }],
      ['show_on_pause', 'bool', 'Show on pause'],
      ['show_on_main', 'bool', 'Show on main'],
      ['show_on_other', 'bool', 'Show on other'],
      ['header_text', 'text', 'Header'],
      ['body_text', 'text', 'Body'],
      ['header_font_size_px', 'int', 'Header font'],
      ['body_font_size_px', 'int', 'Body font'],
      ['header_font_color', 'color', 'Header color'],
      ['body_font_color', 'color', 'Body color'],
      ['text_align', 'select', 'Align'],
      ['text_shadow', 'bool', 'Shadow'],
      ['padding_h_px', 'int', 'Pad H'],
      ['padding_v_px', 'int', 'Pad V'],
      ['line_separation_px', 'int', 'Line sep'],
    ];
    fields.forEach(([key, type, label, opts]) => {
      const extra = opts || {};
      const fake = {
        path: 'chrome.' + key,
        type,
        label,
        options: type === 'select' ? ALIGNS : undefined,
        min: extra.min != null ? extra.min : (type === 'float' ? 0.5 : undefined),
        max: extra.max != null ? extra.max : (type === 'float' ? 4 : undefined),
        step: extra.step != null ? extra.step : (type === 'float' ? 0.05 : undefined),
      };
      const row = renderField(fake);
      const inp = row.querySelector('input,select');
      inp.id = 'comp_cb_' + key;
      delete inp.dataset.compPath;
      inp.dataset.cbKey = key;
      inp.dataset.compType = type;
      if (type === 'bool') inp.checked = !!b[key];
      else if (type === 'color') inp.value = colorToHex(b[key], '#ffffff');
      else if (type === 'chrome' || type === 'chrome_orientation' || type === 'select') inp.value = String(b[key] ?? '');
      else inp.value = b[key] != null ? b[key] : '';
      editor.appendChild(row);
    });
  }

  function commitChromeEditor() {
    const boxes = chromeBoxesArr();
    if (!boxes.length || _chromeIndex < 0 || _chromeIndex >= boxes.length) return;
    const defaults = defaultChromeBox(_chromeIndex + 1);
    const b = Object.assign({}, defaults, boxes[_chromeIndex]);
    document.querySelectorAll('#comp_chrome_editor [data-cb-key]').forEach((el) => {
      const key = el.dataset.cbKey;
      const type = el.dataset.compType;
      if (type === 'bool') b[key] = !!el.checked;
      else if (type === 'int') {
        const n = parseInt(el.value, 10);
        b[key] = Number.isFinite(n) ? n : (defaults[key] != null ? defaults[key] : 0);
      } else if (type === 'float') {
        const n = parseFloat(el.value);
        let val = Number.isFinite(n) ? n : (defaults[key] != null ? defaults[key] : 0);
        if (el.min !== '') val = Math.max(parseFloat(el.min), val);
        if (el.max !== '') val = Math.min(parseFloat(el.max), val);
        b[key] = val;
      } else if (type === 'color') b[key] = el.value;
      else b[key] = el.value;
    });
    boxes[_chromeIndex] = b;
  }

  function buildShell() {
    _root.innerHTML = `
      <p class="sub companion-lead">Remote layout/UI for SPD Companion. Enable <strong>Settings → Remote → poll</strong> once (leave push-on-save off). Does not sync OBS password or file paths.</p>
      <div class="companion-layout">
        <nav class="companion-nav" id="companionNav"></nav>
        <div class="companion-pages" id="companionPages"></div>
      </div>
      <div class="companion-footer">
        <span data-comp-rev class="companion-rev">Rev 0</span>
        <span data-comp-dirty class="companion-dirty-label">Saved</span>
        <button type="button" id="companionSettingsSave">Save to Flask</button>
        <button type="button" id="companionSettingsReload">Reload</button>
        <button type="button" id="companionUndoBtn" title="Restore previous revision">Undo last save</button>
      </div>
    `;
    const nav = _root.querySelector('#companionNav');
    const pages = _root.querySelector('#companionPages');
    TABS.forEach((t) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'companion-nav-btn';
      btn.dataset.tab = t.id;
      btn.textContent = t.label;
      btn.addEventListener('click', () => showTab(t.id));
      nav.appendChild(btn);
      const page = document.createElement('div');
      page.className = 'companion-page';
      page.dataset.page = t.id;
      page.hidden = true;
      pages.appendChild(page);
      buildPage(page, t.id);
    });
    _root.querySelector('#companionSettingsSave').addEventListener('click', save);
    _root.querySelector('#companionSettingsReload').addEventListener('click', () => {
      load().then(() => { if (_msg) _msg('Companion settings reloaded', true); });
    });
    _root.querySelector('#companionUndoBtn').addEventListener('click', undoLast);
    showTab(_activeTab);
    if (location.hash && location.hash.startsWith('#companion-')) {
      const id = location.hash.slice('#companion-'.length).replace(/-/g, '_');
      if (TABS.some((t) => t.id === id)) showTab(id);
    }
  }

  function buildPage(page, id) {
    if (id === 'status') {
      page.innerHTML = `
        <h3 class="companion-page-title">Status</h3>
        <p class="sub">HTML is the source of truth for remote-safe layout. Seed once from the companion (F2 → Remote → Upload current to Flask), then edit here.</p>
        <div class="row"><span class="sub">Heartbeat:</span> <span id="compHeartbeat">—</span></div>
        <div class="row" style="margin-top:0.5rem;gap:0.5rem;flex-wrap:wrap;">
          <button type="button" id="compRefreshHeartbeat">Refresh status</button>
        </div>
        <p class="sub" style="margin-top:0.75rem;">Presets</p>
        <div class="row" style="gap:0.5rem;flex-wrap:wrap;">
          <select id="compPresetPick" style="min-width:140px;"></select>
          <button type="button" id="compPresetApply">Apply preset</button>
          <input type="text" id="compPresetName" placeholder="new preset name" style="width:140px;">
          <button type="button" id="compPresetSave">Save as preset</button>
          <button type="button" id="compPresetDelete">Delete</button>
        </div>
      `;
      page.querySelector('#compRefreshHeartbeat').addEventListener('click', refreshHeartbeat);
      page.querySelector('#compPresetApply').addEventListener('click', applyPreset);
      page.querySelector('#compPresetSave').addEventListener('click', savePreset);
      page.querySelector('#compPresetDelete').addEventListener('click', deletePreset);
      return;
    }
    if (id === 'scene_gates') {
      page.innerHTML = `
        <h3 class="companion-page-title">Scene gates</h3>
        <p class="sub">Horizontal (main window)</p>
        <div id="compSceneGatesH" class="companion-gates"></div>
        <p class="sub" style="margin-top:0.75rem;">Vertical window</p>
        <div id="compSceneGatesV" class="companion-gates"></div>
      `;
      return;
    }
    if (id === 'chrome') {
      page.innerHTML = `
        <h3 class="companion-page-title">Chrome boxes</h3>
        <div class="row">
          <label>Layout</label>
          <select id="comp_chrome_profile">
            <option value="main">Main</option>
            <option value="vertical">Vertical</option>
          </select>
        </div>
        <div class="row" style="gap:0.5rem;flex-wrap:wrap;">
          <select id="comp_chrome_pick" style="min-width:160px;"></select>
          <button type="button" id="comp_chrome_add">Add</button>
          <button type="button" id="comp_chrome_remove">Remove</button>
        </div>
        <div id="comp_chrome_editor" class="companion-fields"></div>
      `;
      page.querySelector('#comp_chrome_profile').addEventListener('change', (e) => {
        commitChromeEditor();
        _chromeProfile = e.target.value;
        _chromeIndex = 0;
        refreshChromeEditor();
        markDirty();
      });
      page.querySelector('#comp_chrome_pick').addEventListener('change', (e) => {
        commitChromeEditor();
        _chromeIndex = parseInt(e.target.value, 10) || 0;
        refreshChromeEditor();
      });
      page.querySelector('#comp_chrome_add').addEventListener('click', () => {
        commitChromeEditor();
        const boxes = chromeBoxesArr();
        if (boxes.length >= 16) { if (_msg) _msg('Max 16 chrome boxes', false); return; }
        boxes.push(defaultChromeBox(boxes.length + 1));
        _chromeIndex = boxes.length - 1;
        refreshChromeEditor();
        markDirty();
      });
      page.querySelector('#comp_chrome_remove').addEventListener('click', () => {
        const boxes = chromeBoxesArr();
        if (!boxes.length) return;
        boxes.splice(_chromeIndex, 1);
        _chromeIndex = Math.max(0, _chromeIndex - 1);
        refreshChromeEditor();
        markDirty();
      });
      return;
    }
    if (id === 'alerts') {
      page.innerHTML = `
        <h3 class="companion-page-title">Alerts</h3>
        <div class="companion-page-body"></div>
        <h4>Custom tip toasts</h4>
        <p class="sub">Rotating tips in the alert zone (yield to command toasts). Scene gates: Tip toasts. UDP: {"ui":"tip","title":"…","message":"…"}</p>
        <div class="row" style="gap:0.5rem;flex-wrap:wrap;">
          <select id="comp_tip_pick" style="min-width:160px;"></select>
          <button type="button" id="comp_tip_add">Add</button>
          <button type="button" id="comp_tip_remove">Remove</button>
        </div>
        <div id="comp_tip_editor" class="companion-fields"></div>
      `;
      appendFields(page.querySelector('.companion-page-body'), FIELD_GROUPS.alerts || []);
      page.querySelector('#comp_tip_pick').addEventListener('change', (e) => {
        commitTipEditor();
        _tipIndex = parseInt(e.target.value, 10) || 0;
        refreshTipEditor();
      });
      page.querySelector('#comp_tip_add').addEventListener('click', () => {
        commitTipEditor();
        const tips = customAlertsArr();
        if (tips.length >= 16) { if (_msg) _msg('Max 16 tips', false); return; }
        tips.push(defaultCustomAlert(tips.length + 1));
        _tipIndex = tips.length - 1;
        refreshTipEditor();
        markDirty();
      });
      page.querySelector('#comp_tip_remove').addEventListener('click', () => {
        commitTipEditor();
        const tips = customAlertsArr();
        if (!tips.length) return;
        tips.splice(_tipIndex, 1);
        _tipIndex = Math.max(0, _tipIndex - 1);
        refreshTipEditor();
        markDirty();
      });
      return;
    }
    if (id === 'advanced') {
      page.innerHTML = `
        <h3 class="companion-page-title">Advanced JSON</h3>
        <p class="sub">Escape hatch. Save still collects all tabs; editing JSON then Save uses this blob merged with tab fields (tabs win on conflict for mapped fields).</p>
        <textarea id="companionSettingsJson" rows="14" class="companion-json"></textarea>
        <div class="row" style="margin-top:0.5rem;gap:0.5rem;flex-wrap:wrap;">
          <button type="button" id="compSyncJsonFromTabs">Refresh JSON from tabs</button>
          <button type="button" id="compApplyJsonToForms">Apply JSON → forms</button>
        </div>
      `;
      page.querySelector('#companionSettingsJson').addEventListener('input', markDirty);
      page.querySelector('#compSyncJsonFromTabs').addEventListener('click', () => {
        collectAll();
        if (_msg) _msg('JSON refreshed from tabs', true);
      });
      page.querySelector('#compApplyJsonToForms').addEventListener('click', applyJsonToForms);
      return;
    }
    const title = TABS.find((t) => t.id === id)?.label || id;
    page.innerHTML = `<h3 class="companion-page-title">${title}</h3><div class="companion-page-body"></div>`;
    const groupKey = id === 'vertical' ? 'vertical_zones' : id === 'bestiary_hud' ? 'bestiary_hud' : id;
    const fields = FIELD_GROUPS[groupKey] || FIELD_GROUPS[id] || [];
    appendFields(page.querySelector('.companion-page-body'), fields);
  }

  function showTab(id) {
    if (_activeTab === 'chrome') commitChromeEditor();
    if (_activeTab === 'alerts') commitTipEditor();
    _activeTab = id;
    _root.querySelectorAll('.companion-nav-btn').forEach((b) => {
      b.classList.toggle('active', b.dataset.tab === id);
    });
    _root.querySelectorAll('.companion-page').forEach((p) => {
      p.hidden = p.dataset.page !== id;
    });
    try { history.replaceState(null, '', '#companion-' + id.replace(/_/g, '-')); } catch (_) {}
  }

  function collectAll() {
    if (_activeTab === 'chrome') commitChromeEditor();
    if (_activeTab === 'alerts') commitTipEditor();
    Object.keys(FIELD_GROUPS).forEach((gk) => {
      FIELD_GROUPS[gk].forEach(collectField);
    });
    if (!_settings.ui) _settings.ui = {};
    if (!_settings.ui_vertical) _settings.ui_vertical = {};
    if (!_settings.network) _settings.network = {};
    if (document.getElementById('compSceneGatesH')) {
      _settings.ui.main_scene_show = collectSceneGates('compSceneGatesH');
    }
    if (document.getElementById('compSceneGatesV')) {
      _settings.ui_vertical.scene_show = collectSceneGates('compSceneGatesV');
    }
    const ta = document.getElementById('companionSettingsJson');
    if (ta) ta.value = JSON.stringify(_settings, null, 2);
  }

  function applyJsonToForms() {
    const ta = document.getElementById('companionSettingsJson');
    if (!ta) return;
    try {
      const parsed = JSON.parse(ta.value || '{}');
      if (!parsed || typeof parsed !== 'object') throw new Error('object required');
      _settings = parsed;
      if (!_settings.network) _settings.network = {};
      if (!_settings.ui) _settings.ui = {};
      if (!_settings.ui_vertical) _settings.ui_vertical = {};
      fillAll();
      markDirty();
      if (_msg) _msg('JSON applied to forms', true);
    } catch (e) {
      if (_msg) _msg('JSON invalid: ' + e.message, false);
    }
  }

  function fillAll() {
    _suppressDirty = true;
    Object.keys(FIELD_GROUPS).forEach((gk) => {
      FIELD_GROUPS[gk].forEach(fillField);
    });
    fillSceneGates('compSceneGatesH', (_settings.ui && _settings.ui.main_scene_show) || {});
    fillSceneGates('compSceneGatesV', (_settings.ui_vertical && _settings.ui_vertical.scene_show) || {});
    const ta = document.getElementById('companionSettingsJson');
    if (ta) ta.value = JSON.stringify(_settings, null, 2);
    const prof = document.getElementById('comp_chrome_profile');
    if (prof) prof.value = _chromeProfile;
    refreshChromeEditor();
    refreshTipEditor();
    _suppressDirty = false;
    clearDirty();
    updateFooter();
    refreshHeartbeat();
    loadPresetList();
  }

  function validate() {
    const errs = [];
    Object.keys(FIELD_GROUPS).forEach((gk) => {
      FIELD_GROUPS[gk].forEach((f) => {
        if (f.type !== 'int' && f.type !== 'float') return;
        const el = document.getElementById(fieldId(f.path));
        if (!el) return;
        const n = f.type === 'int' ? parseInt(el.value, 10) : parseFloat(el.value);
        if (!Number.isFinite(n)) errs.push(f.label + ' invalid');
        if (f.min != null && n < f.min) errs.push(f.label + ' < ' + f.min);
        if (f.max != null && n > f.max) errs.push(f.label + ' > ' + f.max);
      });
    });
    return errs;
  }

  function save() {
    const errs = validate();
    if (errs.length) {
      if (_msg) _msg('Companion: ' + errs[0], false);
      return Promise.resolve(false);
    }
    collectAll();
    return fetch('/api/companion-settings', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ settings: _settings, source: 'html' }),
    })
      .then((r) => r.json())
      .then((data) => {
        if (data.error) throw new Error(data.error);
        applyDoc(data);
        if (_msg) _msg('Companion settings saved (rev ' + (data.revision || '?') + ')', true);
        if (_log) _log('Companion settings saved');
        return true;
      })
      .catch((e) => { if (_msg) _msg('Companion save failed: ' + e.message, false); return false; });
  }

  function applyDoc(doc) {
    _doc = doc || { revision: 0, settings: {} };
    _settings = (_doc.settings && typeof _doc.settings === 'object')
      ? JSON.parse(JSON.stringify(_doc.settings))
      : { network: {}, ui: {}, ui_vertical: {} };
    if (!_settings.network) _settings.network = {};
    if (!_settings.ui) _settings.ui = {};
    if (!_settings.ui_vertical) _settings.ui_vertical = {};
    // Godot puts vertical_window_enabled inside ui_vertical remote dict
    fillAll();
  }

  function load() {
    return fetch('/api/companion-settings')
      .then((r) => r.json())
      .then((data) => {
        if (data && data.error) throw new Error(data.error);
        applyDoc(data);
        return data;
      })
      .catch((e) => { console.warn('companion-settings load', e); });
  }

  function refreshHeartbeat() {
    const el = document.getElementById('compHeartbeat');
    if (!el) return;
    fetch('/api/companion-settings/heartbeat')
      .then((r) => r.json())
      .then((d) => {
        if (d.error) throw new Error(d.error);
        if (!d.last_seen) {
          el.textContent = 'No companion heartbeat yet (enable Remote poll)';
          return;
        }
        const ago = Math.max(0, Math.floor(Date.now() / 1000 - d.last_seen));
        el.textContent = 'Seen ' + ago + 's ago · applied rev ' + (d.applied_revision ?? '?') +
          (d.server_revision != null ? ' · server rev ' + d.server_revision : '');
      })
      .catch(() => { el.textContent = 'Heartbeat unavailable'; });
  }

  function loadPresetList() {
    const pick = document.getElementById('compPresetPick');
    if (!pick) return;
    fetch('/api/companion-settings/presets')
      .then((r) => r.json())
      .then((d) => {
        const names = (d && d.presets) || [];
        pick.innerHTML = '';
        names.forEach((n) => {
          const o = document.createElement('option');
          o.value = n;
          o.textContent = n;
          pick.appendChild(o);
        });
      })
      .catch(() => {});
  }

  function applyPreset() {
    const name = document.getElementById('compPresetPick')?.value;
    if (!name) return;
    fetch('/api/companion-settings/presets/' + encodeURIComponent(name) + '/apply', { method: 'POST' })
      .then((r) => r.json())
      .then((data) => {
        if (data.error) throw new Error(data.error);
        applyDoc(data);
        if (_msg) _msg('Preset applied (rev ' + data.revision + ')', true);
      })
      .catch((e) => { if (_msg) _msg('Preset apply failed: ' + e.message, false); });
  }

  function savePreset() {
    const name = (document.getElementById('compPresetName')?.value || '').trim();
    if (!name) { if (_msg) _msg('Enter a preset name', false); return; }
    collectAll();
    fetch('/api/companion-settings/presets', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name, settings: _settings }),
    })
      .then((r) => r.json())
      .then((d) => {
        if (d.error) throw new Error(d.error);
        loadPresetList();
        if (_msg) _msg('Preset saved: ' + name, true);
      })
      .catch((e) => { if (_msg) _msg('Preset save failed: ' + e.message, false); });
  }

  function deletePreset() {
    const name = document.getElementById('compPresetPick')?.value;
    if (!name) return;
    if (!confirm('Delete preset "' + name + '"?')) return;
    fetch('/api/companion-settings/presets/' + encodeURIComponent(name), { method: 'DELETE' })
      .then((r) => r.json())
      .then((d) => {
        if (d.error) throw new Error(d.error);
        loadPresetList();
        if (_msg) _msg('Preset deleted', true);
      })
      .catch((e) => { if (_msg) _msg('Delete failed: ' + e.message, false); });
  }

  function undoLast() {
    fetch('/api/companion-settings/undo', { method: 'POST' })
      .then((r) => r.json())
      .then((data) => {
        if (data.error) throw new Error(data.error);
        applyDoc(data);
        if (_msg) _msg('Restored previous revision (now rev ' + data.revision + ')', true);
      })
      .catch((e) => { if (_msg) _msg('Undo failed: ' + e.message, false); });
  }

  function init(opts) {
    _root = document.getElementById(opts.rootId || 'companionPanelRoot');
    if (!_root) return;
    _msg = opts.showMsg || null;
    _log = opts.logActivity || null;
    _onDirty = typeof opts.onDirty === 'function' ? opts.onDirty : null;
    buildShell();
    load();
  }

  global.CompanionSettingsPanel = {
    init,
    load,
    save,
    isDirty: () => _dirty,
  };
})(window);
