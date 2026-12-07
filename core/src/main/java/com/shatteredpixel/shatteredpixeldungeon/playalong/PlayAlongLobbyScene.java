/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.Modifiers;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongLobbyVotes.ResolvedLobbyRules;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyState;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.Button;
import com.shatteredpixel.shatteredpixeldungeon.ui.ExitButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.IconButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.ScrollPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.TitleBackground;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndMessage;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.MovieClip;
import com.watabou.noosa.NinePatch;
import com.watabou.noosa.TextureFilm;
import com.watabou.noosa.audio.Music;
import com.watabou.noosa.audio.Sample;
import com.watabou.noosa.ui.Component;
import com.watabou.utils.RectF;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen pre-run Play Along lobby with hero selection, live player roster,
 * and tri-state voting ballot for game mode, challenges, and pacts.
 */
public class PlayAlongLobbyScene extends PixelScene {

	private enum MainTab {
		PLAYERS,
		MODE,
		CHALLENGES,
		PACTS
	}

	private enum PactGroup {
		HERO(Modifiers.HERO_PACTS, "pacts_hero"),
		FOES(Modifiers.FOES_PACTS, "pacts_foes"),
		SPOILS(Modifiers.SPOILS_PACTS, "pacts_spoils");

		final int[] masks;
		final String key;

		PactGroup(int[] masks, String key) {
			this.masks = masks;
			this.key = key;
		}
	}

	private enum VoteKind {
		MODE,
		CHALLENGE,
		PACT
	}

	private static final int COLOR_HOST = 0xFFD740;
	private static final int COLOR_CLIENT = 0x88DDFF;
	private static final int COLOR_FOR = 0x55FF55;
	private static final int COLOR_AGAINST = 0xFF6666;
	private static final int COLOR_MUTED = 0x999999;

	private MainTab activeTab = MainTab.MODE;
	private PactGroup activePactGroup = PactGroup.HERO;

	private long lastStateVersion = Long.MIN_VALUE;
	private HeroClass lastLocalHero = null;
	private float copyFeedbackTimer = 0f;

	// Layout bounds
	private boolean isLandscape;
	private boolean isHost;
	private float headerLeft;
	private float headerRightLimit;
	private float headerTop;
	private float ballotX;
	private float ballotTop;
	private float ballotW;
	private float ballotBottom;
	private float rosterX;
	private float rosterTop;
	private float rosterW;
	private float rosterBottom;

	// Header
	private RenderedTextBlock txtRoomTitle;
	private RenderedTextBlock txtPlayerCount;
	private RedButton btnCopyLink;
	private RedButton btnName;
	private ExitButton btnExit;

	// Banner
	private NinePatch bannerBg;
	private RenderedTextBlock txtBanner;

	// Hero Picker
	private final List<HeroBtn> heroBtns = new ArrayList<>();

	// Roster & Ballot containers
	private NinePatch rosterPanelBg;
	private ScrollPane rosterPane;
	private final List<LobbyPlayerCard> playerCards = new ArrayList<>();
	private RenderedTextBlock txtNoPlayers;

	private NinePatch ballotPanelBg;
	private ScrollPane ballotPane;
	private final List<VoteRow> voteRows = new ArrayList<>();
	private MainTab builtBallotTab = null;
	private PactGroup builtPactGroup = null;
	private boolean builtShatterAllowed = true;

	// Tabs & Sub-header
	private final List<TabBtn> tabBtns = new ArrayList<>();
	private final List<SubFilterBtn> pactFilterBtns = new ArrayList<>();
	private RedButton btnVotingToggle;
	private RenderedTextBlock txtVotingOffNote;

	// Bottom bar
	private RedButton btnReady;
	private RedButton btnStart;

	// Cached local vote masks for immediate responsiveness
	private int shadowModeFor = 0;
	private int shadowModeAgainst = 0;
	private int shadowChalFor = 0;
	private int shadowChalAgainst = 0;
	private int shadowModFor = 0;
	private int shadowModAgainst = 0;
	private boolean shadowSynced = false;

	@Override
	public void create() {
		super.create();

		Music.INSTANCE.playTracks(
				new String[]{Assets.Music.THEME_1, Assets.Music.THEME_2},
				new float[]{1, 1},
				false);

		uiCamera.visible = false;

		int camW = Camera.main.width;
		int camH = Camera.main.height;
		RectF insets = getCommonInsets();

		TitleBackground bg = new TitleBackground(camW, camH);
		add(bg);

		isLandscape = landscape();
		isHost = PlayAlongService.isLobbyHost();
		if (isLandscape && activeTab == MainTab.PLAYERS) {
			activeTab = MainTab.MODE;
		} else if (!isLandscape && activeTab == null) {
			activeTab = MainTab.PLAYERS;
		}

		float pad = isLandscape ? 4f : 2f;
		float left = insets.left + pad;
		float top = insets.top + 2f;
		float usableW = camW - insets.left - insets.right - pad * 2f;
		float usableH = camH - insets.top - insets.bottom - 4f;

		// 1. Static background panels (behind ScrollPanes)
		bannerBg = Chrome.get(Chrome.Type.TOAST_TR);
		add(bannerBg);
		txtBanner = PixelScene.renderTextBlock(isLandscape ? 7 : 6);
		add(txtBanner);

		rosterPanelBg = Chrome.get(Chrome.Type.TOAST);
		add(rosterPanelBg);
		ballotPanelBg = Chrome.get(Chrome.Type.TOAST);
		add(ballotPanelBg);

		// 2. ScrollPanes BEFORE overlay buttons/controls so newest-first dispatch doesn't swallow taps
		rosterPane = new ScrollPane(new Component());
		add(rosterPane);

		ballotPane = new ScrollPane(new Component());
		add(ballotPane);

		// 3. Header Bar
		headerLeft = left;
		headerTop = top;

		btnExit = new ExitButton() {
			@Override
			protected void onClick() {
				handleExit();
			}
		};
		btnExit.setPos(camW - insets.right - btnExit.width(), insets.top);
		add(btnExit);

		float rightCursor = btnExit.left() - 2f;

		btnName = new RedButton(Messages.get(this, "name_btn"), 6) {
			@Override
			protected void onClick() {
				promptDisplayName();
			}
		};
		float nameW = Math.max(28f, btnName.reqWidth() + 6f);
		btnName.setRect(rightCursor - nameW, top + 1f, nameW, 16f);
		add(btnName);
		rightCursor = btnName.left() - 2f;

		if (isHost) {
			String copyLabel = (isLandscape || usableW >= 180f) ? Messages.get(this, "copy_link") : "";
			btnCopyLink = new RedButton(copyLabel, 6) {
				@Override
				protected void onClick() {
					PlayAlongService.copyCurrentHostJoinLink();
					String code = PlayAlongService.relayRoomCode();
					if (code != null && !code.isEmpty()) {
						copyFeedbackTimer = 1.5f;
						updateCopyButtonLabel();
					}
				}
			};
			btnCopyLink.icon(Icons.get(Icons.COPY));
			float copyW = Math.max(18f, btnCopyLink.reqWidth() + 6f);
			btnCopyLink.setRect(rightCursor - copyW, top + 1f, copyW, 16f);
			add(btnCopyLink);
			rightCursor = btnCopyLink.left() - 2f;
		}
		headerRightLimit = rightCursor;

		txtRoomTitle = PixelScene.renderTextBlock(isLandscape ? 8 : 7);
		txtRoomTitle.hardlight(0xFFCC66);
		add(txtRoomTitle);

		txtPlayerCount = PixelScene.renderTextBlock(6);
		txtPlayerCount.hardlight(0xCCCCCC);
		add(txtPlayerCount);

		float headerBottom = top + 20f;
		if (!isLandscape) {
			// Reserve extra vertical room if title + player count stack in narrow portrait
			headerBottom = top + 22f;
		}

		// 4. Live Winning Rules / Countdown Banner
		float bannerY = headerBottom + 1f;
		float bannerH = 14f;
		bannerBg.x = left;
		bannerBg.y = bannerY;
		bannerBg.size(usableW, bannerH);

		// 5. Bottom Action Bar
		float bottomH = 20f;
		float bottomY = top + usableH - bottomH;
		if (isHost) {
			float btnW = (usableW - 4f) / 2f;
			btnReady = new RedButton(Messages.get(this, "btn_ready"), 8) {
				@Override
				protected void onClick() {
					toggleLocalReady();
				}
			};
			btnReady.setRect(left, bottomY, btnW, bottomH);
			add(btnReady);

			btnStart = new RedButton(Messages.get(this, "btn_start"), 8) {
				@Override
				protected void onClick() {
					if (!PlayAlongService.launchHostRunFromLobby()) {
						ShatteredPixelDungeon.scene().addToFront(new WndMessage(
								Messages.get(PlayAlongLobbyScene.class, "no_save_slots")
						));
					}
				}
			};
			btnStart.icon(Icons.get(Icons.ENTER));
			btnStart.textColor(Window.TITLE_COLOR);
			btnStart.setRect(left + btnW + 4f, bottomY, btnW, bottomH);
			add(btnStart);
		} else {
			float btnW = Math.min(usableW, 140f);
			btnReady = new RedButton(Messages.get(this, "btn_ready"), 8) {
				@Override
				protected void onClick() {
					toggleLocalReady();
				}
			};
			btnReady.setRect(left + (usableW - btnW) / 2f, bottomY, btnW, bottomH);
			add(btnReady);
		}

		// 6. Main Area: Hero Picker + Roster + Ballot Tabs
		float contentTop = bannerY + bannerH + 3f;
		float contentBottom = bottomY - 3f;

		if (isLandscape) {
			float leftW = Math.max(92f, Math.round(usableW * 0.40f));
			float rightX = left + leftW + 4f;
			float rightW = usableW - leftW - 4f;

			layoutHeroPicker(left, contentTop, leftW, 20f);

			rosterX = left;
			rosterTop = contentTop + 22f;
			rosterW = leftW;
			rosterBottom = contentBottom;

			layoutTabs(rightX, contentTop, rightW, 16f, false);

			ballotX = rightX;
			ballotTop = contentTop + 18f;
			ballotW = rightW;
			ballotBottom = contentBottom;
		} else {
			layoutHeroPicker(left, contentTop, usableW, 20f);

			float tabY = contentTop + 22f;
			layoutTabs(left, tabY, usableW, 16f, true);

			float bodyTop = tabY + 18f;
			rosterX = left;
			rosterTop = bodyTop;
			rosterW = usableW;
			rosterBottom = contentBottom;

			ballotX = left;
			ballotTop = bodyTop;
			ballotW = usableW;
			ballotBottom = contentBottom;
		}

		// Sub-header controls (Voting toggle, Pact sub-filters, Voting OFF note)
		for (PactGroup group : PactGroup.values()) {
			SubFilterBtn sub = new SubFilterBtn(group);
			add(sub);
			pactFilterBtns.add(sub);
		}

		if (isHost) {
			btnVotingToggle = new RedButton(Messages.get(this, "voting_on"), 6) {
				@Override
				protected void onClick() {
					LobbyState cur = safeLobbyState();
					PlayAlongService.setLobbyVotingEnabled(!cur.votingEnabled);
				}
			};
			add(btnVotingToggle);
		}

		txtVotingOffNote = PixelScene.renderTextBlock(Messages.get(this, "voting_off_note"), 6);
		txtVotingOffNote.hardlight(0xFFCC66);
		add(txtVotingOffNote);

		txtNoPlayers = PixelScene.renderTextBlock(Messages.get(this, "no_players"), 7);
		txtNoPlayers.hardlight(COLOR_MUTED);
		rosterPane.content().add(txtNoPlayers);

		lastStateVersion = PlayAlongService.getLobbyStateVersion();
		lastLocalHero = PlayAlongService.getLocalLobbyHeroClass();
		refreshFromState();
	}

	private void layoutHeroPicker(float x, float y, float totalW, float h) {
		HeroClass[] classes = HeroClass.values();
		float gap = 1f;
		float btnW = (totalW - gap * (classes.length - 1)) / classes.length;
		for (int i = 0; i < classes.length; i++) {
			HeroBtn btn = new HeroBtn(classes[i]);
			btn.setRect(x + i * (btnW + gap), y, btnW, h);
			add(btn);
			heroBtns.add(btn);
		}
	}

	private void layoutTabs(float x, float y, float totalW, float h, boolean includePlayers) {
		List<MainTab> tabs = new ArrayList<>();
		if (includePlayers) tabs.add(MainTab.PLAYERS);
		tabs.add(MainTab.MODE);
		tabs.add(MainTab.CHALLENGES);
		tabs.add(MainTab.PACTS);

		float gap = includePlayers ? 1f : 2f;
		float tabW = (totalW - gap * (tabs.size() - 1)) / tabs.size();
		for (int i = 0; i < tabs.size(); i++) {
			TabBtn btn = new TabBtn(tabs.get(i), tabW);
			btn.setRect(x + i * (tabW + gap), y, tabW, h);
			add(btn);
			tabBtns.add(btn);
		}
	}

	@Override
	public void update() {
		super.update();

		if (copyFeedbackTimer > 0f) {
			copyFeedbackTimer -= Game.elapsed;
			if (copyFeedbackTimer <= 0f) {
				copyFeedbackTimer = 0f;
				updateCopyButtonLabel();
			}
		}

		long ver = PlayAlongService.getLobbyStateVersion();
		HeroClass localHero = PlayAlongService.getLocalLobbyHeroClass();
		if (ver != lastStateVersion || localHero != lastLocalHero) {
			lastStateVersion = ver;
			lastLocalHero = localHero;
			refreshFromState();
		}
	}

	@Override
	protected void onBackPressed() {
		for (Object member : members) {
			if (member instanceof Window) {
				return;
			}
		}
		handleExit();
	}

	private void handleExit() {
		if (PlayAlongService.isLobbyHost()) {
			ShatteredPixelDungeon.scene().addToFront(new WndOptions(
					Messages.get(this, "leave_title"),
					Messages.get(this, "leave_body"),
					Messages.get(this, "leave_close"),
					Messages.get(this, "leave_stay")) {
				@Override
				public void onSelect(int index) {
					if (index == 0) {
						PlayAlongService.leaveLobbyToTitle(true);
					}
				}
			});
		} else {
			PlayAlongService.leaveLobbyToTitle(false);
		}
	}

	private void promptDisplayName() {
		String cur = PlayAlongService.getLocalLobbyUsername();
		if (cur == null) cur = "";
		ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
				Messages.get(this, "name_title"),
				Messages.get(this, "name_prompt"),
				cur,
				16,
				false,
				Messages.get(this, "ok"),
				Messages.get(this, "cancel")) {
			@Override
			public void onSelect(boolean positive, String text) {
				if (!positive || text == null || text.trim().isEmpty()) return;
				PlayAlongService.setLocalLobbyDisplayName(text);
			}
		});
	}

	private void updateCopyButtonLabel() {
		if (btnCopyLink == null) return;
		boolean wide = isLandscape || (Camera.main.width >= 180);
		if (copyFeedbackTimer > 0f) {
			btnCopyLink.text(wide ? Messages.get(this, "copied") : "");
			btnCopyLink.textColor(COLOR_FOR);
		} else {
			btnCopyLink.text(wide ? Messages.get(this, "copy_link") : "");
			btnCopyLink.textColor(0xFFFFFF);
		}
	}

	private LobbyState safeLobbyState() {
		LobbyState state = PlayAlongService.getCurrentLobbyState();
		return state != null ? state : new LobbyState();
	}

	private LobbyPlayerState findLocalPlayer(LobbyState state) {
		if (state == null || state.players == null) return null;
		String localUid = PlayAlongService.getLocalUserId();
		if (localUid != null && !localUid.isEmpty()) {
			for (LobbyPlayerState p : state.players) {
				if (p != null && localUid.equals(p.userId)) {
					return p;
				}
			}
		}
		if (isHost) {
			for (LobbyPlayerState p : state.players) {
				if (p != null && p.isHost) {
					return p;
				}
			}
		}
		return null;
	}

	private boolean isLocalPlayer(LobbyPlayerState p) {
		if (p == null) return false;
		String localUid = PlayAlongService.getLocalUserId();
		if (localUid != null && !localUid.isEmpty() && localUid.equals(p.userId)) {
			return true;
		}
		return isHost && p.isHost && (localUid == null || localUid.isEmpty());
	}

	private void syncShadowVotesFromLocal(LobbyPlayerState local) {
		if (local == null) return;
		shadowModeFor = local.modeForMask;
		shadowModeAgainst = local.modeAgainstMask;
		shadowChalFor = local.challengeForMask;
		shadowChalAgainst = local.challengeAgainstMask;
		shadowModFor = local.modifierForMask;
		shadowModAgainst = local.modifierAgainstMask;
		shadowSynced = true;
	}

	private void toggleLocalReady() {
		LobbyState state = safeLobbyState();
		LobbyPlayerState local = findLocalPlayer(state);
		boolean currentlyReady = local != null && local.ready;
		PlayAlongService.setLocalLobbyReady(!currentlyReady);
	}

	private void refreshFromState() {
		LobbyState state = safeLobbyState();
		LobbyPlayerState local = findLocalPlayer(state);
		if (local != null) {
			syncShadowVotesFromLocal(local);
		}

		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
				state.players, state.votingEnabled, state.shatterAllowed);

		// Prefer authoritative winning fields from LobbyState when present
		boolean winShatter = state.shatterAllowed && state.winningShatter;
		int winChals = state.winningChallenges;
		int winMods = state.winningModifiers;

		updateHeader(state);
		updateBanner(state, winShatter, winChals, winMods);
		updateHeroButtons();
		updateTabButtons();
		updateVisibilityAndSubheader(state);
		updateRoster(state);
		updateBallot(state, rules, winShatter, winChals, winMods);
		updateBottomBar(local);
	}

	private void updateHeader(LobbyState state) {
		String code = state.roomCode != null ? state.roomCode.trim() : "";
		if (code.isEmpty()) {
			code = PlayAlongService.relayRoomCode();
		}
		String titleStr = (code != null && !code.isEmpty())
				? Messages.get(this, "room_title", code)
				: Messages.get(this, "room_connecting");
		int maxTitleW = (int) Math.max(40f, headerRightLimit - headerLeft);
		txtRoomTitle.maxWidth(maxTitleW);
		txtRoomTitle.text(titleStr);
		txtRoomTitle.setPos(headerLeft, headerTop + 1f);
		align(txtRoomTitle);

		int count = state.players != null ? state.players.size() : 0;
		String countStr = count == 1
				? Messages.get(this, "player_count_one")
				: Messages.get(this, "player_count", count);
		txtPlayerCount.text(countStr);

		if (txtRoomTitle.right() + 6f + txtPlayerCount.width() <= headerRightLimit) {
			txtPlayerCount.setPos(txtRoomTitle.right() + 6f,
					txtRoomTitle.top() + (txtRoomTitle.height() - txtPlayerCount.height()) / 2f);
		} else {
			txtPlayerCount.setPos(headerLeft, txtRoomTitle.bottom() + 1f);
		}
		align(txtPlayerCount);
	}

	private void updateBanner(LobbyState state, boolean winShatter, int winChals, int winMods) {
		if (state.countdownSec >= 0) {
			bannerBg.hardlight(1.35f, 1.15f, 0.55f);
			txtBanner.hardlight(COLOR_HOST);
			txtBanner.text(Messages.get(this, "banner_countdown", state.countdownSec));
		} else {
			bannerBg.resetColor();
			int chalCount = Challenges.activeChallenges(winChals);
			int pactCount = Modifiers.activeModifiers(Modifiers.sanitize(winMods));

			String modeStr = Messages.get(this, winShatter ? "banner_mode_shatter" : "banner_mode_standard");
			String chalStr = chalCount == 1
					? Messages.get(this, "banner_chals_one")
					: Messages.get(this, "banner_chals", chalCount);
			String pactStr = pactCount == 1
					? Messages.get(this, "banner_pacts_one")
					: Messages.get(this, "banner_pacts", pactCount);

			txtBanner.hardlight(winShatter || chalCount > 0 || pactCount > 0 ? 0xEEFFEE : 0xDDDDDD);
			txtBanner.text(Messages.get(this, "banner_summary", modeStr, chalStr, pactStr));
		}

		txtBanner.maxWidth((int) Math.max(40f, bannerBg.width - 8f));
		txtBanner.setPos(
				bannerBg.x + (bannerBg.width - txtBanner.width()) / 2f,
				bannerBg.y + (bannerBg.height - txtBanner.height()) / 2f
		);
		align(txtBanner);
	}

	private void updateHeroButtons() {
		HeroClass selected = PlayAlongService.getLocalLobbyHeroClass();
		for (HeroBtn btn : heroBtns) {
			btn.setSelected(btn.heroClass == selected);
		}
	}

	private void updateTabButtons() {
		for (TabBtn btn : tabBtns) {
			btn.setSelected(btn.tab == activeTab);
		}
	}

	private void updateVisibilityAndSubheader(LobbyState state) {
		boolean showRoster = isLandscape || activeTab == MainTab.PLAYERS;
		boolean showBallot = isLandscape || activeTab != MainTab.PLAYERS;

		rosterPanelBg.visible = showRoster;
		rosterPane.visible = rosterPane.active = showRoster;

		ballotPanelBg.visible = showBallot;
		ballotPane.visible = ballotPane.active = showBallot;

		boolean showPactFilters = showBallot && activeTab == MainTab.PACTS;
		boolean showVotingToggle = showBallot && isHost;
		boolean showVotingOffNote = showBallot && !isHost && !state.votingEnabled;

		float subY = ballotTop;
		if (showPactFilters || showVotingToggle) {
			float rowH = 14f;
			float rightEdge = ballotX + ballotW;

			if (showVotingToggle) {
				btnVotingToggle.visible = btnVotingToggle.active = true;
				btnVotingToggle.text(Messages.get(this, state.votingEnabled ? "voting_on" : "voting_off"));
				btnVotingToggle.textColor(state.votingEnabled ? COLOR_FOR : 0xFFCC66);
				float toggleW = showPactFilters
						? Math.min(ballotW * 0.42f, Math.max(46f, btnVotingToggle.reqWidth() + 6f))
						: ballotW;
				btnVotingToggle.setRect(rightEdge - toggleW, subY, toggleW, rowH);
				rightEdge = btnVotingToggle.left() - 2f;
			} else if (btnVotingToggle != null) {
				btnVotingToggle.visible = btnVotingToggle.active = false;
			}

			if (showPactFilters) {
				float availW = Math.max(60f, rightEdge - ballotX);
				float gap = 1f;
				float subW = (availW - gap * (pactFilterBtns.size() - 1)) / pactFilterBtns.size();
				for (int i = 0; i < pactFilterBtns.size(); i++) {
					SubFilterBtn btn = pactFilterBtns.get(i);
					btn.visible = btn.active = true;
					btn.setRect(ballotX + i * (subW + gap), subY, subW, rowH);
					btn.setSelected(btn.group == activePactGroup);
				}
			} else {
				for (SubFilterBtn btn : pactFilterBtns) {
					btn.visible = btn.active = false;
				}
			}
			subY += rowH + 2f;
		} else {
			if (btnVotingToggle != null) {
				btnVotingToggle.visible = btnVotingToggle.active = false;
			}
			for (SubFilterBtn btn : pactFilterBtns) {
				btn.visible = btn.active = false;
			}
		}

		if (showVotingOffNote) {
			txtVotingOffNote.visible = true;
			txtVotingOffNote.maxWidth((int) Math.max(40f, ballotW));
			txtVotingOffNote.setPos(ballotX + (ballotW - txtVotingOffNote.width()) / 2f, subY);
			align(txtVotingOffNote);
			subY = txtVotingOffNote.bottom() + 2f;
		} else {
			txtVotingOffNote.visible = false;
		}

		if (showRoster) {
			float rH = Math.max(24f, rosterBottom - rosterTop);
			rosterPanelBg.x = rosterX;
			rosterPanelBg.y = rosterTop;
			rosterPanelBg.size(rosterW, rH);
		}

		if (showBallot) {
			float bH = Math.max(24f, ballotBottom - subY);
			ballotPanelBg.x = ballotX;
			ballotPanelBg.y = subY;
			ballotPanelBg.size(ballotW, bH);
		}
	}

	private void updateRoster(LobbyState state) {
		List<LobbyPlayerState> players = state.players != null ? state.players : new ArrayList<>();
		float innerW = Math.max(40f, rosterPanelBg.innerWidth());
		float innerH = Math.max(20f, rosterPanelBg.innerHeight() + 2f);

		if (players.isEmpty()) {
			clearRosterCards();
			txtNoPlayers.visible = true;
			txtNoPlayers.setPos((innerW - txtNoPlayers.width()) / 2f, 8f);
			align(txtNoPlayers);
			rosterPane.content().setSize(innerW, Math.max(txtNoPlayers.bottom() + 8f, 1f));
			rosterPane.setRect(
					rosterPanelBg.x + rosterPanelBg.marginLeft(),
					rosterPanelBg.y + rosterPanelBg.marginTop() - 1f,
					innerW,
					innerH
			);
			return;
		}

		txtNoPlayers.visible = false;
		boolean sameShape = canReuseRosterCards(players);
		float savedScrollY = rosterPane.contentCamera().scroll.y;

		if (!sameShape) {
			clearRosterCards();
			Component content = rosterPane.content();
			float pos = 0f;
			for (LobbyPlayerState p : players) {
				LobbyPlayerCard card = new LobbyPlayerCard(innerW);
				card.updateData(p, isLocalPlayer(p), state.votingEnabled);
				card.setRect(0, pos, innerW, card.preferredHeight());
				content.add(card);
				playerCards.add(card);
				pos = card.bottom() + 2f;
			}
			content.setSize(innerW, Math.max(pos, 1f));
		} else {
			float pos = 0f;
			for (int i = 0; i < players.size(); i++) {
				LobbyPlayerCard card = playerCards.get(i);
				card.updateData(players.get(i), isLocalPlayer(players.get(i)), state.votingEnabled);
				card.setRect(0, pos, innerW, card.preferredHeight());
				pos = card.bottom() + 2f;
			}
			rosterPane.content().setSize(innerW, Math.max(pos, 1f));
		}

		rosterPane.setRect(
				rosterPanelBg.x + rosterPanelBg.marginLeft(),
				rosterPanelBg.y + rosterPanelBg.marginTop() - 1f,
				innerW,
				innerH
		);
		rosterPane.scrollTo(0, savedScrollY);
	}

	private boolean canReuseRosterCards(List<LobbyPlayerState> players) {
		if (players.size() != playerCards.size()) return false;
		for (int i = 0; i < players.size(); i++) {
			LobbyPlayerState p = players.get(i);
			String uid = p != null && p.userId != null ? p.userId : "";
			if (!uid.equals(playerCards.get(i).boundUserId)) {
				return false;
			}
		}
		return true;
	}

	private void clearRosterCards() {
		Component content = rosterPane.content();
		for (LobbyPlayerCard card : playerCards) {
			content.remove(card);
			card.destroy();
		}
		playerCards.clear();
	}

	private void updateBallot(LobbyState state, ResolvedLobbyRules rules,
	                          boolean winShatter, int winChals, int winMods) {
		MainTab ballotTab = activeTab == MainTab.PLAYERS ? MainTab.MODE : activeTab;
		float innerW = Math.max(40f, ballotPanelBg.innerWidth());
		float innerH = Math.max(20f, ballotPanelBg.innerHeight() + 2f);

		boolean needsRebuild = builtBallotTab != ballotTab
				|| (ballotTab == MainTab.PACTS && builtPactGroup != activePactGroup)
				|| (ballotTab == MainTab.MODE && builtShatterAllowed != state.shatterAllowed)
				|| voteRows.isEmpty()
				|| Math.abs(voteRows.get(0).width() - innerW) > 0.5f;

		float savedScrollY = ballotPane.contentCamera().scroll.y;
		if (needsRebuild) {
			rebuildBallotRows(ballotTab, innerW, state.shatterAllowed);
			savedScrollY = 0f;
		}

		LobbyPlayerState local = findLocalPlayer(state);
		int mFor = local != null ? local.modeForMask : shadowModeFor;
		int mAgainst = local != null ? local.modeAgainstMask : shadowModeAgainst;
		int cFor = local != null ? local.challengeForMask : shadowChalFor;
		int cAgainst = local != null ? local.challengeAgainstMask : shadowChalAgainst;
		int modFor = local != null ? local.modifierForMask : shadowModFor;
		int modAgainst = local != null ? local.modifierAgainstMask : shadowModAgainst;

		for (VoteRow row : voteRows) {
			int forCount = 0;
			int againstCount = 0;
			int myVote = 0;
			boolean passing = false;
			boolean rowEnabled = state.votingEnabled || isHost;
			boolean allowAgainst = state.votingEnabled;
			String disabledNote = null;

			if (row.kind == VoteKind.MODE) {
				if (row.bit == PlayAlongLobbyVotes.MODE_STANDARD_BIT) {
					forCount = rules.modeStandardFor;
					againstCount = rules.modeStandardAgainst;
					passing = !winShatter;
					if (!state.votingEnabled && isHost) {
						myVote = !winShatter ? 1 : 0;
					} else {
						myVote = voteValue(mFor, mAgainst, row.bit);
					}
				} else {
					forCount = rules.modeShatterFor;
					againstCount = rules.modeShatterAgainst;
					passing = winShatter;
					if (!state.shatterAllowed) {
						rowEnabled = false;
						allowAgainst = false;
						disabledNote = Messages.get(this, "shatter_disabled");
					}
					if (!state.votingEnabled && isHost) {
						myVote = (state.shatterAllowed && winShatter) ? 1 : 0;
					} else {
						myVote = voteValue(mFor, mAgainst, row.bit);
					}
				}
			} else if (row.kind == VoteKind.CHALLENGE) {
				int idx = indexOfBit(Challenges.MASKS, row.bit);
				if (idx >= 0) {
					forCount = rules.challengeFor[idx];
					againstCount = rules.challengeAgainst[idx];
				}
				passing = (winChals & row.bit) != 0;
				myVote = voteValue(cFor, cAgainst, row.bit);
			} else {
				int idx = indexOfBit(Modifiers.MASKS, row.bit);
				if (idx >= 0) {
					forCount = rules.modifierFor[idx];
					againstCount = rules.modifierAgainst[idx];
				}
				passing = (winMods & row.bit) != 0;
				myVote = voteValue(modFor, modAgainst, row.bit);
			}

			row.updateState(forCount, againstCount, myVote, passing, rowEnabled, allowAgainst, disabledNote);
		}

		float totalH = 0f;
		for (VoteRow row : voteRows) {
			totalH = Math.max(totalH, row.bottom());
		}
		ballotPane.content().setSize(innerW, Math.max(totalH + 2f, 1f));
		ballotPane.setRect(
				ballotPanelBg.x + ballotPanelBg.marginLeft(),
				ballotPanelBg.y + ballotPanelBg.marginTop() - 1f,
				innerW,
				innerH
		);
		ballotPane.scrollTo(0, savedScrollY);
	}

	private void rebuildBallotRows(MainTab ballotTab, float innerW, boolean shatterAllowed) {
		Component content = ballotPane.content();
		for (VoteRow row : voteRows) {
			content.remove(row);
			row.destroy();
		}
		voteRows.clear();

		builtBallotTab = ballotTab;
		builtPactGroup = activePactGroup;
		builtShatterAllowed = shatterAllowed;

		float pos = 0f;
		if (ballotTab == MainTab.MODE) {
			pos = addVoteRow(content, pos, innerW, VoteKind.MODE,
					PlayAlongLobbyVotes.MODE_STANDARD_BIT,
					Messages.get(this, "mode_standard"),
					Messages.get(this, "mode_standard_desc"),
					false);
			pos = addVoteRow(content, pos, innerW, VoteKind.MODE,
					PlayAlongLobbyVotes.MODE_SHATTER_BIT,
					Messages.get(this, "mode_shatter"),
					Messages.get(this, "mode_shatter_desc"),
					!shatterAllowed);
		} else if (ballotTab == MainTab.CHALLENGES) {
			for (int i = 0; i < Challenges.NAME_IDS.length; i++) {
				String id = Challenges.NAME_IDS[i];
				pos = addVoteRow(content, pos, innerW, VoteKind.CHALLENGE,
						Challenges.MASKS[i],
						Messages.titleCase(Messages.get(Challenges.class, id)),
						Messages.get(Challenges.class, id + "_desc"),
						false);
			}
		} else {
			for (int bit : activePactGroup.masks) {
				if (!Modifiers.isImplemented(bit)) continue;
				String id = Modifiers.idForMask(bit);
				if (id == null) continue;
				pos = addVoteRow(content, pos, innerW, VoteKind.PACT,
						bit,
						Messages.titleCase(Messages.get(Modifiers.class, id)),
						Messages.get(Modifiers.class, id + "_desc"),
						false);
			}
		}
	}

	private float addVoteRow(Component content, float pos, float innerW,
	                         VoteKind kind, int bit, String label, String desc, boolean hasNote) {
		VoteRow row = new VoteRow(kind, bit, label, desc, innerW, hasNote);
		row.setRect(0, pos, innerW, row.preferredHeight());
		content.add(row);
		voteRows.add(row);
		return row.bottom() + 2f;
	}

	private void updateBottomBar(LobbyPlayerState local) {
		boolean localReady = local != null && local.ready;
		btnReady.text(Messages.get(this, localReady ? "btn_unready" : "btn_ready"));
		btnReady.icon(Icons.get(localReady ? Icons.CHECKED : Icons.UNCHECKED));
		btnReady.textColor(localReady ? COLOR_FOR : 0xFFFFFF);
	}

	private void castVote(VoteKind kind, int bit, int delta) {
		LobbyState state = safeLobbyState();
		LobbyPlayerState local = findLocalPlayer(state);
		if (local != null && !shadowSynced) {
			syncShadowVotesFromLocal(local);
		}
		if (!state.votingEnabled && !isHost) {
			return;
		}
		if (kind == VoteKind.MODE && bit == PlayAlongLobbyVotes.MODE_SHATTER_BIT && !state.shatterAllowed) {
			return;
		}

		int modeFor = local != null ? local.modeForMask : shadowModeFor;
		int modeAgainst = local != null ? local.modeAgainstMask : shadowModeAgainst;
		int chalFor = local != null ? local.challengeForMask : shadowChalFor;
		int chalAgainst = local != null ? local.challengeAgainstMask : shadowChalAgainst;
		int modFor = local != null ? local.modifierForMask : shadowModFor;
		int modAgainst = local != null ? local.modifierAgainstMask : shadowModAgainst;

		if (!state.votingEnabled) {
			// Host direct toggle mode: [+] switches option ON/OFF, [-] is disabled
			if (delta <= 0) return;
			if (kind == VoteKind.MODE) {
				if (bit == PlayAlongLobbyVotes.MODE_SHATTER_BIT) {
					boolean currentlyShatter = (modeFor & PlayAlongLobbyVotes.MODE_SHATTER_BIT) != 0;
					modeFor = currentlyShatter
							? PlayAlongLobbyVotes.MODE_STANDARD_BIT
							: PlayAlongLobbyVotes.MODE_SHATTER_BIT;
				} else {
					modeFor = PlayAlongLobbyVotes.MODE_STANDARD_BIT;
				}
				modeAgainst = 0;
			} else if (kind == VoteKind.CHALLENGE) {
				chalFor ^= bit;
				chalAgainst &= ~bit;
			} else {
				modFor ^= bit;
				modAgainst &= ~bit;
			}
		} else {
			if (kind == VoteKind.MODE) {
				int cur = voteValue(modeFor, modeAgainst, bit);
				int next = (cur == delta) ? 0 : delta;
				modeFor &= ~bit;
				modeAgainst &= ~bit;
				if (next > 0) modeFor |= bit;
				else if (next < 0) modeAgainst |= bit;
			} else if (kind == VoteKind.CHALLENGE) {
				int cur = voteValue(chalFor, chalAgainst, bit);
				int next = (cur == delta) ? 0 : delta;
				chalFor &= ~bit;
				chalAgainst &= ~bit;
				if (next > 0) chalFor |= bit;
				else if (next < 0) chalAgainst |= bit;
			} else {
				int cur = voteValue(modFor, modAgainst, bit);
				int next = (cur == delta) ? 0 : delta;
				modFor &= ~bit;
				modAgainst &= ~bit;
				if (next > 0) modFor |= bit;
				else if (next < 0) modAgainst |= bit;
			}
		}

		shadowModeFor = modeFor;
		shadowModeAgainst = modeAgainst;
		shadowChalFor = chalFor;
		shadowChalAgainst = chalAgainst;
		shadowModFor = modFor;
		shadowModAgainst = modAgainst;
		shadowSynced = true;

		PlayAlongService.setLocalLobbyVotes(
				modeFor, modeAgainst, chalFor, chalAgainst, modFor, modAgainst);
	}

	private static int voteValue(int forMask, int againstMask, int bit) {
		if ((forMask & bit) != 0) return 1;
		if ((againstMask & bit) != 0) return -1;
		return 0;
	}

	private static int indexOfBit(int[] masks, int bit) {
		for (int i = 0; i < masks.length; i++) {
			if (masks[i] == bit) return i;
		}
		return -1;
	}

	private static HeroClass parseHeroClass(String raw) {
		if (raw != null && !raw.trim().isEmpty()) {
			try {
				return HeroClass.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return HeroClass.WARRIOR;
	}

	private static String tabTitle(MainTab tab) {
		switch (tab) {
			case PLAYERS:
				return Messages.get(PlayAlongLobbyScene.class, "tab_players");
			case MODE:
				return Messages.get(PlayAlongLobbyScene.class, "tab_mode");
			case CHALLENGES:
				return Messages.get(PlayAlongLobbyScene.class, "tab_challenges");
			case PACTS:
			default:
				return Messages.get(PlayAlongLobbyScene.class, "tab_pacts");
		}
	}

	// ---- Inner UI Widgets ----

	private class HeroBtn extends StyledButton {
		final HeroClass heroClass;
		private boolean selected = false;

		HeroBtn(HeroClass hc) {
			super(Chrome.Type.GREY_BUTTON_TR, "");
			this.heroClass = hc;
			icon(Icons.get(hc));
		}

		void setSelected(boolean selected) {
			this.selected = selected;
			applySelectedVisual();
		}

		private void applySelectedVisual() {
			if (selected) {
				bg.hardlight(1.45f, 1.30f, 0.55f);
				if (icon != null) icon.alpha(1.0f);
			} else {
				bg.resetColor();
				if (icon != null) icon.alpha(0.65f);
			}
		}

		@Override
		protected void onPointerUp() {
			super.onPointerUp();
			applySelectedVisual();
		}

		@Override
		protected void onClick() {
			PlayAlongService.setLocalLobbyHero(heroClass);
			updateHeroButtons();
		}

		@Override
		protected String hoverText() {
			return Messages.titleCase(heroClass.title());
		}
	}

	private class TabBtn extends StyledButton {
		final MainTab tab;
		private boolean selected = false;

		TabBtn(MainTab tab, float maxW) {
			super(Chrome.Type.GREY_BUTTON_TR, tabTitle(tab), fitTabFontSize(tabTitle(tab), maxW));
			this.tab = tab;
		}

		void setSelected(boolean selected) {
			this.selected = selected;
			applySelectedVisual();
		}

		private void applySelectedVisual() {
			if (selected) {
				bg.hardlight(1.35f, 1.25f, 0.70f);
				textColor(Window.TITLE_COLOR);
			} else {
				bg.resetColor();
				textColor(0xAAAAAA);
			}
		}

		@Override
		protected void onPointerUp() {
			super.onPointerUp();
			applySelectedVisual();
		}

		@Override
		protected void onClick() {
			if (activeTab != tab) {
				activeTab = tab;
				refreshFromState();
			}
		}
	}

	private static int fitTabFontSize(String label, float maxW) {
		for (int size = 7; size >= 5; size--) {
			RenderedTextBlock probe = PixelScene.renderTextBlock(label, size);
			if (probe.width() <= maxW - 4f) {
				return size;
			}
		}
		return 5;
	}

	private class SubFilterBtn extends StyledButton {
		final PactGroup group;
		private boolean selected = false;

		SubFilterBtn(PactGroup group) {
			super(Chrome.Type.GREY_BUTTON_TR, Messages.get(PlayAlongLobbyScene.class, group.key), 6);
			this.group = group;
		}

		void setSelected(boolean selected) {
			this.selected = selected;
			applySelectedVisual();
		}

		private void applySelectedVisual() {
			if (selected) {
				bg.hardlight(1.35f, 1.25f, 0.70f);
				textColor(Window.TITLE_COLOR);
			} else {
				bg.resetColor();
				textColor(0xAAAAAA);
			}
		}

		@Override
		protected void onPointerUp() {
			super.onPointerUp();
			applySelectedVisual();
		}

		@Override
		protected void onClick() {
			if (activePactGroup != group) {
				activePactGroup = group;
				refreshFromState();
			}
		}
	}

	private class LobbyPlayerCard extends Button {

		private static final int FRAME_W = 12;
		private static final int FRAME_H = 15;
		private static final int MIN_H = 22;

		String boundUserId = "";
		private LobbyPlayerState boundPlayer;
		private boolean boundVotingEnabled = true;
		private HeroClass currentHero = null;

		private NinePatch bg;
		private MovieClip sprite;
		private RenderedTextBlock txtName;
		private RenderedTextBlock txtReady;
		private RenderedTextBlock txtVotes;
		private float cardWidth;
		private float prefH = MIN_H;

		LobbyPlayerCard(float width) {
			super();
			this.cardWidth = width;
			enableScrollPassthrough();
		}

		@Override
		protected void createChildren() {
			super.createChildren();

			bg = Chrome.get(Chrome.Type.GREY_BUTTON_TR);
			add(bg);

			sprite = new MovieClip();
			add(sprite);

			txtName = PixelScene.renderTextBlock(6);
			add(txtName);

			txtReady = PixelScene.renderTextBlock(6);
			add(txtReady);

			txtVotes = PixelScene.renderTextBlock(5);
			txtVotes.hardlight(0xCCCCCC);
			add(txtVotes);
		}

		void updateData(LobbyPlayerState player, boolean isLocal, boolean votingEnabled) {
			this.boundPlayer = player != null ? player : new LobbyPlayerState();
			this.boundUserId = this.boundPlayer.userId != null ? this.boundPlayer.userId : "";
			this.boundVotingEnabled = votingEnabled;

			HeroClass hc = parseHeroClass(this.boundPlayer.heroClass);
			if (hc != currentHero) {
				currentHero = hc;
				sprite.texture(hc.spritesheet());
				TextureFilm film = new TextureFilm(HeroSprite.tiers(), 0, FRAME_W, FRAME_H);
				MovieClip.Animation idle = new MovieClip.Animation(1, true);
				idle.frames(film, 0, 0, 0, 1, 0, 0, 1, 1);
				sprite.play(idle, true);
			}

			String rawName = (this.boundPlayer.username != null && !this.boundPlayer.username.trim().isEmpty())
					? this.boundPlayer.username.trim()
					: hc.title();
			String display = (this.boundPlayer.isHost ? "* " : "") + rawName
					+ (isLocal ? " " + Messages.get(PlayAlongLobbyScene.class, "you_tag") : "");

			int nameMaxW = (int) Math.max(32f, cardWidth - 18f - 30f);
			txtName.maxWidth(nameMaxW);
			txtName.text(display);
			txtName.hardlight(this.boundPlayer.isHost ? COLOR_HOST : COLOR_CLIENT);

			txtReady.text(Messages.get(PlayAlongLobbyScene.class,
					this.boundPlayer.ready ? "ready_label" : "not_ready_label"));
			txtReady.hardlight(this.boundPlayer.ready ? COLOR_FOR : 0xAAAAAA);

			int allowedC = PlayAlongLobbyVotes.allowedChallengeMask();
			int allowedM = PlayAlongLobbyVotes.allowedModifierMask();
			int forCount = Integer.bitCount(PlayAlongLobbyVotes.sanitizeForMask(
					this.boundPlayer.modeForMask, PlayAlongLobbyVotes.MODE_ALL_MASK))
					+ Integer.bitCount(PlayAlongLobbyVotes.sanitizeForMask(
					this.boundPlayer.challengeForMask, allowedC))
					+ Integer.bitCount(PlayAlongLobbyVotes.sanitizeForMask(
					this.boundPlayer.modifierForMask, allowedM));
			int againstCount = Integer.bitCount(PlayAlongLobbyVotes.sanitizeAgainstMask(
					this.boundPlayer.modeForMask, this.boundPlayer.modeAgainstMask,
					PlayAlongLobbyVotes.MODE_ALL_MASK))
					+ Integer.bitCount(PlayAlongLobbyVotes.sanitizeAgainstMask(
					this.boundPlayer.challengeForMask, this.boundPlayer.challengeAgainstMask, allowedC))
					+ Integer.bitCount(PlayAlongLobbyVotes.sanitizeAgainstMask(
					this.boundPlayer.modifierForMask, this.boundPlayer.modifierAgainstMask, allowedM));

			txtVotes.text(Messages.get(PlayAlongLobbyScene.class, "votes_badge", forCount, againstCount));
			txtVotes.hardlight((forCount > 0 || againstCount > 0) ? 0xDDDDDD : 0x777777);

			prefH = Math.max(MIN_H, txtName.height() + 8f);
		}

		float preferredHeight() {
			return prefH;
		}

		@Override
		protected void layout() {
			super.layout();
			bg.x = x;
			bg.y = y;
			bg.size(width, height);

			sprite.x = x + 3f;
			sprite.y = y + (height - FRAME_H) / 2f;
			align(sprite);

			float rightEdge = x + width - 3f;
			txtReady.setPos(rightEdge - txtReady.width(), y + 3f);
			align(txtReady);

			txtVotes.setPos(rightEdge - txtVotes.width(), y + height - txtVotes.height() - 3f);
			align(txtVotes);

			txtName.setPos(x + 18f, y + (height - txtName.height()) / 2f);
			align(txtName);
		}

		@Override
		protected void onPointerDown() {
			bg.brightness(1.2f);
		}

		@Override
		protected void onPointerUp() {
			bg.resetColor();
		}

		@Override
		protected void onClick() {
			if (boundPlayer == null) return;
			Sample.INSTANCE.play(Assets.Sounds.CLICK);
			ShatteredPixelDungeon.scene().addToFront(
					new WndLobbyPlayerVotes(boundPlayer, boundVotingEnabled));
		}
	}

	private class VoteRow extends Component {

		private static final float BTN_W = 16f;
		private static final float BTN_H = 16f;
		private static final float INFO_W = 14f;

		final VoteKind kind;
		final int bit;
		private final String descText;
		private final boolean wideMode;

		private NinePatch bg;
		private RenderedTextBlock txtLabel;
		private RenderedTextBlock txtTally;
		private RenderedTextBlock txtNote;
		private IconButton btnInfo;
		private RedButton btnPlus;
		private RedButton btnMinus;

		private float prefH;

		VoteRow(VoteKind kind, int bit, String labelText, String descText, float rowWidth, boolean hasNote) {
			super();
			this.kind = kind;
			this.bit = bit;
			this.descText = descText;
			this.wideMode = rowWidth >= 165f;

			bg = Chrome.get(Chrome.Type.GREY_BUTTON_TR);
			add(bg);

			int controlsW = (int) (INFO_W + BTN_W * 2 + (wideMode ? 36f : 6f));
			int labelMaxW = (int) Math.max(40f, rowWidth - controlsW - 6f);

			txtLabel = PixelScene.renderTextBlock(labelText, wideMode ? 7 : 6);
			txtLabel.maxWidth(labelMaxW);
			add(txtLabel);

			txtTally = PixelScene.renderTextBlock(wideMode ? 6 : 5);
			add(txtTally);

			txtNote = PixelScene.renderTextBlock(5);
			txtNote.hardlight(0xFF8888);
			txtNote.maxWidth(labelMaxW);
			txtNote.visible = hasNote;
			add(txtNote);

			btnInfo = new IconButton(Icons.get(Icons.INFO)) {
				@Override
				protected void onPointerDown() {
					if (icon() != null) icon().brightness(1.5f);
				}

				@Override
				protected void onClick() {
					Sample.INSTANCE.play(Assets.Sounds.CLICK);
					ShatteredPixelDungeon.scene().addToFront(new WndMessage(VoteRow.this.descText));
				}
			};
			btnInfo.enableScrollPassthrough();
			add(btnInfo);

			btnPlus = new RedButton("+", 7) {
				@Override
				protected void onPointerDown() {
					if (active) bg.brightness(1.2f);
				}

				@Override
				protected void onClick() {
					if (!active) return;
					Sample.INSTANCE.play(Assets.Sounds.CLICK);
					castVote(VoteRow.this.kind, VoteRow.this.bit, +1);
				}
			};
			btnPlus.enableScrollPassthrough();
			add(btnPlus);

			btnMinus = new RedButton("-", 7) {
				@Override
				protected void onPointerDown() {
					if (active) bg.brightness(1.2f);
				}

				@Override
				protected void onClick() {
					if (!active) return;
					Sample.INSTANCE.play(Assets.Sounds.CLICK);
					castVote(VoteRow.this.kind, VoteRow.this.bit, -1);
				}
			};
			btnMinus.enableScrollPassthrough();
			add(btnMinus);

			float textBlockH = txtLabel.height() + (wideMode ? 0f : 7f) + (hasNote ? 8f : 0f);
			prefH = Math.max(wideMode ? 18f : 21f, textBlockH + 4f);
		}

		float preferredHeight() {
			return prefH;
		}

		void updateState(int forCount, int againstCount, int myVote,
		                 boolean passing, boolean rowEnabled, boolean allowAgainst,
		                 String disabledNote) {
			if (disabledNote != null && !disabledNote.isEmpty()) {
				txtLabel.hardlight(COLOR_MUTED);
				txtNote.text(disabledNote);
				txtNote.visible = true;
			} else {
				txtLabel.hardlight(passing ? COLOR_HOST : COLOR_MUTED);
				txtNote.visible = false;
			}

			txtTally.text(Messages.get(PlayAlongLobbyScene.class, "tally", forCount, againstCount));
			txtTally.hardlight(passing ? COLOR_FOR : 0xCCCCCC);

			layout();

			if (!rowEnabled) {
				btnPlus.textColor(0x888888);
				btnMinus.textColor(0x888888);
			} else {
				btnPlus.textColor(myVote > 0 ? COLOR_FOR : 0xCCCCCC);
				btnMinus.textColor((allowAgainst && myVote < 0) ? COLOR_AGAINST : 0xCCCCCC);
			}

			// Apply enable() after layout() and textColor() so disabled alpha is preserved
			btnPlus.enable(rowEnabled);
			btnMinus.enable(rowEnabled && allowAgainst);
		}

		@Override
		protected void layout() {
			super.layout();
			bg.x = x;
			bg.y = y;
			bg.size(width, height);

			float rightEdge = x + width - 2f;
			float btnY = y + (height - BTN_H) / 2f;

			btnMinus.setRect(rightEdge - BTN_W, btnY, BTN_W, BTN_H);
			btnPlus.setRect(btnMinus.left() - 1f - BTN_W, btnY, BTN_W, BTN_H);
			btnInfo.setRect(btnPlus.left() - 1f - INFO_W, btnY, INFO_W, BTN_H);

			if (wideMode) {
				txtTally.setPos(btnInfo.left() - 3f - txtTally.width(),
						y + (height - txtTally.height()) / 2f);
				align(txtTally);

				if (txtNote.visible) {
					txtLabel.setPos(x + 3f, y + 2f);
					txtNote.setPos(x + 3f, txtLabel.bottom() + 1f);
					align(txtNote);
				} else {
					txtLabel.setPos(x + 3f, y + (height - txtLabel.height()) / 2f);
				}
				align(txtLabel);
			} else {
				txtLabel.setPos(x + 3f, y + 2f);
				align(txtLabel);

				txtTally.setPos(x + 3f, txtLabel.bottom() + 1f);
				align(txtTally);

				if (txtNote.visible) {
					txtNote.setPos(x + 3f, txtTally.bottom() + 1f);
					align(txtNote);
				}
			}
		}
	}
}
