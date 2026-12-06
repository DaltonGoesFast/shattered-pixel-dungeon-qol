"""Verify 1:10 donor points conversion and monthly earnings tracker + Flask API."""
from __future__ import annotations

import datetime
import json
import os
import tempfile

import earnings_tracker as et
import points_command as pc
import server as srv


def _with_temp_env(fn):
    def wrapper():
        with tempfile.TemporaryDirectory() as tmp:
            orig_pts = pc.POINTS_FILE
            orig_pts_lock = pc.POINTS_LOCK_FILE
            orig_cfg = pc.CONFIG_FILE
            orig_don_res = pc.DONATION_RESULT_FILE
            orig_srv_cfg = srv.POINTS_CONFIG_FILE
            orig_earn_file = et.EARNINGS_FILE
            orig_is_double = pc.is_double_points_active
            orig_is_top = pc.is_top_summoner
            try:
                pc.POINTS_FILE = os.path.join(tmp, "viewer_points.txt")
                pc.POINTS_LOCK_FILE = pc.POINTS_FILE + ".lock"
                pc.CONFIG_FILE = os.path.join(tmp, "points_config.json")
                pc.DONATION_RESULT_FILE = os.path.join(tmp, "donation_result.txt")
                srv.POINTS_CONFIG_FILE = pc.CONFIG_FILE
                et.EARNINGS_FILE = os.path.join(tmp, "monthly_earnings.json")
                pc.is_double_points_active = lambda: False
                pc.is_top_summoner = lambda _u: False
                with open(pc.CONFIG_FILE, "w", encoding="utf-8") as f:
                    json.dump({"donor_points_per_cent": 10, "donation_multiplier_cap": 4}, f)
                return fn(tmp)
            finally:
                pc.POINTS_FILE = orig_pts
                pc.POINTS_LOCK_FILE = orig_pts_lock
                pc.CONFIG_FILE = orig_cfg
                pc.DONATION_RESULT_FILE = orig_don_res
                srv.POINTS_CONFIG_FILE = orig_srv_cfg
                et.EARNINGS_FILE = orig_earn_file
                pc.is_double_points_active = orig_is_double
                pc.is_top_summoner = orig_is_top
    wrapper.__name__ = fn.__name__
    return wrapper


@_with_temp_env
def test_donor_points_1_to_10_rates(_tmp: str) -> None:
    # $1.00 Superchat = 100 cents = 1000 donor points
    _, msg = pc.cmd_superchat(["1000000", "USD", "Alice", "0", "0"])
    assert msg == "ok|1000", f"expected ok|1000, got {msg}"

    # $0.05 Superchat = 5 cents = 50 donor points
    _, msg = pc.cmd_superchat(["50000", "USD", "Alice", "0", "0"])
    assert msg == "ok|50", f"expected ok|50, got {msg}"

    # 100 Twitch bits = 100 cents = 1000 donor points
    _, msg = pc.cmd_cheer(["100", "Bob", "0", "0"])
    assert msg == "ok|1000", f"expected ok|1000, got {msg}"

    # 1 bit = 10 donor points; with 2x subscriber multiplier = 20
    _, msg = pc.cmd_cheer(["1", "Bob", "1", "0"])
    assert msg == "ok|20", f"expected ok|20, got {msg}"

    # Gifted subs/memberships scale by 10x too (5000 / 10000 / 25000)
    _, msg = pc.cmd_giftmembership(["Carol", "tier 1", "0", "0"])
    assert msg == "ok|5000", f"expected ok|5000, got {msg}"
    _, msg = pc.cmd_giftmembership(["Carol", "tier 2", "0", "0"])
    assert msg == "ok|10000", f"expected ok|10000, got {msg}"
    _, msg = pc.cmd_giftmembership(["Carol", "tier 3", "0", "0"])
    assert msg == "ok|25000", f"expected ok|25000, got {msg}"

    data = pc.read_points()
    assert data["alice"][2] == 1050
    assert data["bob"][2] == 1020
    assert data["carol"][2] == 40000


@_with_temp_env
def test_donor_points_custom_ratio(_tmp: str) -> None:
    with open(pc.CONFIG_FILE, "w", encoding="utf-8") as f:
        json.dump({"donor_points_per_cent": 5}, f)
    _, msg = pc.cmd_cheer(["10", "Dave", "0", "0"])
    assert msg == "ok|50", f"expected ok|50, got {msg}"


@_with_temp_env
def test_legacy_gift_sub_defaults_scale_and_persist(_tmp: str) -> None:
    with open(pc.CONFIG_FILE, "w", encoding="utf-8") as f:
        json.dump({
            "donor_points_per_cent": 10,
            "points_per_gift_sub_tier1": 500,
            "points_per_gift_sub_tier2": 1000,
            "points_per_gift_sub_tier3": 2500,
            "points_per_gift_sub_prime": 500,
            "points_per_gift_membership": 500,
        }, f)
    cfg = pc.load_config()
    assert cfg["points_per_gift_sub_tier1"] == 5000
    assert cfg["points_per_gift_sub_tier2"] == 10000
    assert cfg["points_per_gift_sub_tier3"] == 25000
    assert cfg["points_per_gift_sub_prime"] == 5000
    assert cfg["points_per_gift_membership"] == 5000

    with open(pc.CONFIG_FILE, encoding="utf-8") as f:
        saved = json.load(f)
    assert saved["points_per_gift_sub_tier1"] == 5000
    assert saved["points_per_gift_sub_tier2"] == 10000
    assert saved["points_per_gift_sub_tier3"] == 25000

    with open(pc.CONFIG_FILE, "w", encoding="utf-8") as f:
        json.dump({
            "donor_points_per_cent": 10,
            "points_per_gift_sub_tier1": 750,
            "points_per_gift_sub_tier2": 10000,
        }, f)
    cfg2 = pc.load_config()
    assert cfg2["points_per_gift_sub_tier1"] == 750
    assert cfg2["points_per_gift_sub_tier2"] == 10000
    with open(pc.CONFIG_FILE, encoding="utf-8") as f:
        saved2 = json.load(f)
    assert saved2["points_per_gift_sub_tier1"] == 750
    assert saved2["points_per_gift_sub_tier2"] == 10000


@_with_temp_env
def test_currency_parsing(_tmp: str) -> None:
    orig_rate = pc.fetch_usd_rate
    pc.fetch_usd_rate = lambda code: pc.FALLBACK_RATES.get(str(code).upper()[:3], 1.0)
    try:
        assert et.parse_amount_to_usd_cents("$5.00") == 500
        assert et.parse_amount_to_usd_cents("US$12.34") == 1234
        assert et.parse_amount_to_usd_cents("1,250.50") == 125050
        assert et.parse_amount_to_usd_cents("5,00") == 500
        assert et.parse_amount_to_usd_cents("€10.00") == 1050
        assert et.parse_amount_to_usd_cents("£10.00") == 1270
        assert et.parse_amount_to_usd_cents("", "USD", micro_amount=5_000_000) == 500
    finally:
        pc.fetch_usd_rate = orig_rate


@_with_temp_env
def test_monthly_top3_goal_reset_and_rollover(_tmp: str) -> None:
    nov_ts = datetime.datetime(2026, 11, 15, 12, 0).timestamp()
    dec_ts = datetime.datetime(2026, 12, 2, 12, 0).timestamp()

    et.update_settings(goal_cents=20000, now_ts=nov_ts)
    et.record_event("youtube", "superchat", "Alice", cents=5000, source="http", now_ts=nov_ts)
    et.record_event("twitch", "cheer", "Bob", cents=7500, source="http", now_ts=nov_ts)
    et.record_event("youtube", "membership", "Carol", source="udp", now_ts=nov_ts)  # 499
    et.record_event("twitch", "sub", "Dave", tier="Tier 2", source="udp", now_ts=nov_ts)  # 999
    et.record_event("youtube", "superchat", "Alice", cents=3000, source="http", now_ts=nov_ts)  # Alice total 8000

    snap_nov = et.get_snapshot(now_ts=nov_ts)
    assert snap_nov["month"] == "2026-11"
    assert snap_nov["goal_cents"] == 20000
    assert snap_nov["youtube_cents"] == 8499
    assert snap_nov["twitch_cents"] == 8499
    assert snap_nov["total_cents"] == 16998
    top_names = [d["username"] for d in snap_nov["top_donors"]]
    assert top_names == ["Alice", "Bob", "Dave"], f"unexpected top3: {snap_nov['top_donors']}"
    assert snap_nov["top_donors"][0]["total_cents"] == 8000

    # Auto rollover to December preserves November
    snap_dec = et.get_snapshot(now_ts=dec_ts)
    assert snap_dec["month"] == "2026-12"
    assert snap_dec["total_cents"] == 0
    assert snap_dec["top_donors"] == []
    assert "2026-11" in snap_dec["available_months"]
    assert et.get_snapshot(month="2026-11", now_ts=dec_ts)["total_cents"] == 16998

    # Record in Dec and reset Dec without clearing Nov
    et.record_event("twitch", "cheer", "Eve", cents=1200, source="http", now_ts=dec_ts)
    reset_dec = et.reset_month(goal_cents=15000, now_ts=dec_ts)
    assert reset_dec["total_cents"] == 0
    assert reset_dec["goal_cents"] == 15000
    assert reset_dec["top_donors"] == []
    assert et.get_snapshot(month="2026-11", now_ts=dec_ts)["total_cents"] == 16998


@_with_temp_env
def test_cross_source_deduplication(_tmp: str) -> None:
    ts = datetime.datetime(2026, 12, 2, 18, 0).timestamp()
    # 1) HTTP arrives first, then UDP within 20s -> deduped
    s1 = et.record_event("youtube", "superchat", "Alice", cents=500, source="http", now_ts=ts)
    assert s1["deduped"] is False and s1["total_cents"] == 500
    s2 = et.record_event("youtube", "superchat", "alice", cents=500, source="udp", now_ts=ts + 2.0)
    assert s2["deduped"] is True and s2["total_cents"] == 500

    # 2) Same source back-to-back within 20s -> NOT deduped (two separate superchats)
    s3 = et.record_event("youtube", "superchat", "Alice", cents=300, source="http", now_ts=ts + 4.0)
    assert s3["deduped"] is False and s3["total_cents"] == 800

    # 3) UDP arrives first with foreign formatted amount, HTTP arrives 1s later with exact FX cents (same native microAmount) -> merges & adjusts
    orig_rate = pc.fetch_usd_rate
    pc.fetch_usd_rate = lambda code: pc.FALLBACK_RATES.get(str(code).upper()[:3], 1.0)
    try:
        s4 = et.record_event("youtube", "superchat", "Bob", raw_amount="€10.00", source="udp", now_ts=ts + 5.0)
        assert s4["deduped"] is False and s4["total_cents"] == 1850
        s5 = et.record_event(
            "youtube",
            "superchat",
            "Bob",
            cents=1080,
            currency="EUR",
            micro_amount=10_000_000,
            source="http",
            now_ts=ts + 6.0,
        )
        assert s5["deduped"] is True and s5["total_cents"] == 1880
    finally:
        pc.fetch_usd_rate = orig_rate

    # 4) Gift count upgrade across sources (HTTP 1 -> UDP 5)
    s6 = et.record_event("youtube", "gifted_membership", "Carol", count=1, source="http", now_ts=ts + 8.0)
    assert s6["deduped"] is False
    before = s6["total_cents"]
    s7 = et.record_event("youtube", "gifted_membership", "Carol", count=5, source="udp", now_ts=ts + 9.0)
    assert s7["deduped"] is True
    assert s7["total_cents"] == before + (4 * 499)


@_with_temp_env
def test_flask_endpoints(_tmp: str) -> None:
    client = srv.app.test_client()

    # Points config GET/POST includes donor_points_per_cent
    r = client.get("/api/points-config")
    assert r.status_code == 200
    assert r.get_json()["donor_points_per_cent"] == 10

    # Donation hooks feed both points (1:10) and monthly earnings
    r_sc = client.post("/api/donation/superchat", json={
        "microAmount": 5_000_000,
        "currencyCode": "USD",
        "username": "Alice",
    })
    assert r_sc.status_code == 200
    assert r_sc.get_json()["pointsAdded"] == 5000

    r_ch = client.post("/api/donation/cheer", json={
        "bits": 250,
        "username": "Bob",
    })
    assert r_ch.status_code == 200
    assert r_ch.get_json()["pointsAdded"] == 2500

    r_gm = client.post("/api/donation/gift-membership", json={
        "platform": "youtube",
        "gifter": "Carol",
        "username": "Carol",
        "count": 2,
    })
    assert r_gm.status_code == 200
    assert r_gm.get_json()["pointsAdded"] == 10000

    # Legacy Twitch gift without gifter/platform should NOT miscredit recipient in earnings
    r_legacy = client.post("/api/donation/gift-membership", json={
        "username": "RecipientOnly",
        "tier": "Tier 1",
    })
    assert r_legacy.status_code == 200

    r_earn = client.get("/api/earnings")
    assert r_earn.status_code == 200
    snap = r_earn.get_json()
    assert snap["youtube_cents"] == 500 + (2 * 499)
    assert snap["twitch_cents"] == 250
    assert snap["total_cents"] == 500 + (2 * 499) + 250
    assert [d["username"] for d in snap["top_donors"]] == ["Carol", "Alice", "Bob"]

    # Manual add + goal update + reset
    r_goal = client.post("/api/earnings", json={"goal_usd": 250.0})
    assert r_goal.status_code == 200
    assert r_goal.get_json()["goal_cents"] == 25000

    r_man = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "manual",
        "username": "Dave",
        "amount_usd": 20.0,
        "source": "manual",
    })
    assert r_man.status_code == 200
    assert r_man.get_json()["top_donors"][0]["username"] == "Dave"

    r_rst = client.post("/api/earnings/reset", json={})
    assert r_rst.status_code == 200
    assert r_rst.get_json()["total_cents"] == 0
    assert r_rst.get_json()["top_donors"] == []


@_with_temp_env
def test_twitch_gift_bomb_no_double_count(_tmp: str) -> None:
    ts = datetime.datetime(2026, 12, 2, 19, 0).timestamp()

    # Order A: Legacy 5 single-recipient HTTP calls + 1 UDP bomb (count=5) -> exact $24.95 (2495 cents)
    for i in range(5):
        et.record_event("twitch", "gifted_subs", "GifterA", count=1, source="http", now_ts=ts + i * 0.2)
    s_udp = et.record_event("twitch", "gifted_subs", "GifterA", count=5, source="udp", now_ts=ts + 1.5)
    assert s_udp["total_cents"] == 2495, f"Order A expected 2495, got {s_udp['total_cents']}"

    # Order B: UDP bomb first (count=5), then 5 single HTTP calls -> exact 2495 cents
    et.reset_month(now_ts=ts + 100.0)
    et.record_event("twitch", "gifted_subs", "GifterB", count=5, source="udp", now_ts=ts + 100.0)
    for i in range(5):
        et.record_event("twitch", "gifted_subs", "GifterB", count=1, source="http", now_ts=ts + 100.5 + i * 0.2)
    snap_b = et.get_snapshot(now_ts=ts + 102.0)
    assert snap_b["total_cents"] == 2495, f"Order B expected 2495, got {snap_b['total_cents']}"

    # Order C: Interleaved (3 HTTP -> 1 UDP count=5 -> 2 HTTP) -> exact 2495 cents
    et.reset_month(now_ts=ts + 200.0)
    for i in range(3):
        et.record_event("twitch", "gifted_subs", "GifterC", count=1, source="http", now_ts=ts + 200.0 + i * 0.1)
    et.record_event("twitch", "gifted_subs", "GifterC", count=5, source="udp", now_ts=ts + 200.5)
    for i in range(2):
        et.record_event("twitch", "gifted_subs", "GifterC", count=1, source="http", now_ts=ts + 201.0 + i * 0.1)
    snap_c = et.get_snapshot(now_ts=ts + 202.0)
    assert snap_c["total_cents"] == 2495, f"Order C expected 2495, got {snap_c['total_cents']}"

    # Order D: Flask endpoint with record_earnings / earnings_count + UDP forward
    client = srv.app.test_client()
    client.post("/api/earnings/reset", json={})
    for i in range(5):
        resp = client.post("/api/donation/gift-membership", json={
            "platform": "twitch",
            "gifter": "GifterD",
            "username": f"Recip{i}",
            "tier": "Tier 1",
            "record_earnings": (i == 0),
            "earnings_count": 5 if i == 0 else None,
        })
        assert resp.status_code == 200
        assert resp.get_json()["pointsAdded"] == 5000
    r_udp = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "gifted_subs",
        "username": "GifterD",
        "count": 5,
        "source": "udp",
    })
    assert r_udp.status_code == 200
    assert r_udp.get_json()["total_cents"] == 2495

    # Two separate 1-sub gifts from same gifter within 20s (each gets HTTP + UDP) -> exact 998 cents
    et.reset_month(now_ts=ts + 300.0)
    et.record_event("twitch", "gifted_subs", "GifterE", count=1, source="http", now_ts=ts + 300.0)
    et.record_event("twitch", "gifted_subs", "GifterE", count=1, source="udp", now_ts=ts + 301.0)
    et.record_event("twitch", "gifted_subs", "GifterE", count=1, source="http", now_ts=ts + 303.0)
    et.record_event("twitch", "gifted_subs", "GifterE", count=1, source="udp", now_ts=ts + 304.0)
    snap_e = et.get_snapshot(now_ts=ts + 305.0)
    assert snap_e["total_cents"] == 998, f"Two 1-sub gifts expected 998, got {snap_e['total_cents']}"


@_with_temp_env
def test_same_user_multiple_donations_within_20s(_tmp: str) -> None:
    ts = datetime.datetime(2026, 12, 2, 19, 30).timestamp()

    # $5 HTTP Super Chat then $10 UDP Super Chat 3s later -> NOT swallowed ($15 total)
    s1 = et.record_event("youtube", "superchat", "Alice", cents=500, source="http", now_ts=ts)
    assert s1["total_cents"] == 500
    s2 = et.record_event("youtube", "superchat", "Alice", raw_amount="$10.00", source="udp", now_ts=ts + 3.0)
    assert s2["deduped"] is False
    assert s2["total_cents"] == 1500, f"Expected 1500, got {s2['total_cents']}"

    # 500 bits HTTP then 1000 bits UDP 2s later -> NOT swallowed (1500 cents total)
    et.reset_month(now_ts=ts + 50.0)
    et.record_event("twitch", "cheer", "Alice", cents=500, source="http", now_ts=ts + 50.0)
    c2 = et.record_event("twitch", "cheer", "Alice", cents=1000, source="udp", now_ts=ts + 52.0)
    assert c2["deduped"] is False and c2["total_cents"] == 1500

    # Foreign currency same-donation FX reconciliation (same native EUR 5.00, slight FX diff) -> merges cleanly
    orig_rate = pc.fetch_usd_rate
    pc.fetch_usd_rate = lambda code: pc.FALLBACK_RATES.get(str(code).upper()[:3], 1.0)
    try:
        et.reset_month(now_ts=ts + 100.0)
        f1 = et.record_event("youtube", "superchat", "Boris", raw_amount="€5.00", source="udp", now_ts=ts + 100.0)
        assert f1["total_cents"] == 525
        f2 = et.record_event(
            "youtube",
            "superchat",
            "Boris",
            cents=550,
            currency="EUR",
            micro_amount=5_000_000,
            source="http",
            now_ts=ts + 102.0,
        )
        assert f2["deduped"] is True and f2["total_cents"] == 550

        # Non-USD Super Chats of DIFFERENT amounts within 20s (€5.00 then €5.50) -> MUST NOT merge
        et.reset_month(now_ts=ts + 150.0)
        d1 = et.record_event("youtube", "superchat", "Boris", raw_amount="€5.00", source="udp", now_ts=ts + 150.0)
        assert d1["total_cents"] == 525
        d2 = et.record_event(
            "youtube",
            "superchat",
            "Boris",
            currency="EUR",
            micro_amount=5_500_000,
            source="http",
            now_ts=ts + 152.0,
        )
        assert d2["deduped"] is False and d2["total_cents"] == 525 + 578

        # Same numeric value in DIFFERENT currencies (€5.00 then $5.00) -> MUST NOT merge
        et.reset_month(now_ts=ts + 200.0)
        x1 = et.record_event("youtube", "superchat", "Boris", raw_amount="€5.00", source="udp", now_ts=ts + 200.0)
        assert x1["total_cents"] == 525
        x2 = et.record_event("youtube", "superchat", "Boris", cents=500, currency="USD", source="http", now_ts=ts + 202.0)
        assert x2["deduped"] is False and x2["total_cents"] == 1025
    finally:
        pc.fetch_usd_rate = orig_rate


@_with_temp_env
def test_client_op_id_idempotency(_tmp: str) -> None:
    client = srv.app.test_client()
    r1 = client.post("/api/earnings/event", json={
        "platform": "youtube",
        "kind": "superchat",
        "username": "OfflineDonor",
        "cents": 1200,
        "source": "udp",
        "client_op_id": "op_test_1",
    })
    assert r1.status_code == 200 and r1.get_json()["total_cents"] == 1200

    # Replay same client_op_id -> no double count
    r2 = client.post("/api/earnings/event", json={
        "platform": "youtube",
        "kind": "superchat",
        "username": "OfflineDonor",
        "cents": 1200,
        "source": "udp",
        "client_op_id": "op_test_1",
    })
    assert r2.status_code == 200
    assert r2.get_json()["total_cents"] == 1200
    assert r2.get_json().get("replayed_op") is True

    # Reset with client_op_id, add donation, then replay old reset op -> must NOT wipe new donation
    rr1 = client.post("/api/earnings/reset", json={"client_op_id": "op_reset_1"})
    assert rr1.status_code == 200 and rr1.get_json()["total_cents"] == 0
    client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "cheer",
        "username": "AfterReset",
        "cents": 700,
        "source": "http",
        "client_op_id": "op_after_1",
    })
    rr2 = client.post("/api/earnings/reset", json={"client_op_id": "op_reset_1"})
    assert rr2.status_code == 200
    assert rr2.get_json()["total_cents"] == 700
    assert rr2.get_json().get("replayed_op") is True


@_with_temp_env
def test_youtube_gift_count_awards_scaled_points(_tmp: str) -> None:
    client = srv.app.test_client()
    r = client.post("/api/donation/gift-membership", json={
        "platform": "youtube",
        "gifter": "Carol",
        "username": "Carol",
        "count": 2,
    })
    assert r.status_code == 200
    assert r.get_json()["pointsAdded"] == 10000

    r2 = client.post("/api/donation/gift-membership", json={
        "platform": "youtube",
        "gifter": "Carol",
        "username": "Carol",
        "tier": "Tier 2",
        "count": 3,
    })
    assert r2.status_code == 200
    assert r2.get_json()["pointsAdded"] == 30000
    assert client.get("/api/earnings").get_json()["youtube_cents"] == 5 * 499


@_with_temp_env
def test_plain_subscription_endpoint_and_dedupe(_tmp: str) -> None:
    client = srv.app.test_client()

    # Plain Twitch Tier 2 sub via HTTP when companion is closed -> recorded
    r_sub = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "SubFan",
        "tier": "Tier 2",
    })
    assert r_sub.status_code == 200
    assert r_sub.get_json()["twitch_cents"] == 999

    # Companion UDP also fires within 20s -> deduped cleanly
    r_udp = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "sub",
        "username": "SubFan",
        "tier": "Tier 2",
        "source": "udp",
    })
    assert r_udp.status_code == 200
    assert r_udp.get_json()["twitch_cents"] == 999
    assert r_udp.get_json()["deduped"] is True

    # Plain YouTube membership via HTTP -> recorded under youtube_cents
    r_mem = client.post("/api/donation/membership", json={
        "platform": "youtube",
        "username": "YtMember",
    })
    assert r_mem.status_code == 200
    assert r_mem.get_json()["youtube_cents"] == 499


@_with_temp_env
def test_mixed_tier_gifts_and_subs_within_20s(_tmp: str) -> None:
    ts = datetime.datetime(2026, 12, 2, 20, 0).timestamp()

    # Mixed-tier gifts from same user within 20s arriving out of order -> Tier 1 ($4.99) + Tier 3 ($24.99) = $29.98
    et.record_event("twitch", "gifted_subs", "Alice", count=1, tier="Tier 1", source="http", now_ts=ts)
    et.record_event("twitch", "gifted_subs", "Alice", count=1, tier="Tier 3", source="udp", now_ts=ts + 1.0)
    et.record_event("twitch", "gifted_subs", "Alice", count=1, tier="Tier 3", source="http", now_ts=ts + 2.0)
    snap_gift = et.record_event("twitch", "gifted_subs", "Alice", count=1, tier="Tier 1", source="udp", now_ts=ts + 3.0)
    assert snap_gift["twitch_cents"] == 499 + 2499, f"Expected 2998, got {snap_gift['twitch_cents']}"

    # Mixed-tier plain subs from same user within 20s arriving out of order -> Tier 1 + Tier 3 = $29.98
    et.reset_month(now_ts=ts + 100.0)
    et.record_event("twitch", "sub", "Bob", tier="Tier 1", source="http", now_ts=ts + 100.0)
    et.record_event("twitch", "sub", "Bob", tier="Tier 3", source="udp", now_ts=ts + 101.0)
    et.record_event("twitch", "sub", "Bob", tier="Tier 3", source="http", now_ts=ts + 102.0)
    snap_sub = et.record_event("twitch", "sub", "Bob", tier="Tier 1", source="udp", now_ts=ts + 103.0)
    assert snap_sub["twitch_cents"] == 499 + 2499, f"Expected 2998, got {snap_sub['twitch_cents']}"


@_with_temp_env
def test_multi_month_subs_use_paid_months_not_streak(_tmp: str) -> None:
    client = srv.app.test_client()

    # 6-month Tier 1 prepaid sub (streak=18, paid_months=6) -> $29.94 (6 * 499) + UDP dedupe
    r1 = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "MultiFan",
        "tier": "Tier 1",
        "months": 18,
        "paid_months": 6,
    })
    assert r1.status_code == 200
    assert r1.get_json()["twitch_cents"] == 6 * 499

    r1_udp = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "sub",
        "username": "MultiFan",
        "tier": "Tier 1",
        "months": 18,
        "multi_month_duration": 6,
        "source": "udp",
    })
    assert r1_udp.status_code == 200
    assert r1_udp.get_json()["twitch_cents"] == 6 * 499
    assert r1_udp.get_json()["deduped"] is True

    # Normal 1-month resub with 18-month streak (NO paid_months field) -> 1 * 499, NOT 18 * 499
    client.post("/api/earnings/reset", json={})
    r2 = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "StreakFan",
        "tier": "Tier 1",
        "months": 18,
    })
    assert r2.status_code == 200
    assert r2.get_json()["twitch_cents"] == 499

    # 3-month Tier 2 multi-month sub -> 3 * 999 = 2997 cents
    client.post("/api/earnings/reset", json={})
    r3 = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "Tier2Multi",
        "tier": "Tier 2",
        "multiMonthDuration": 3,
    })
    assert r3.status_code == 200
    assert r3.get_json()["twitch_cents"] == 3 * 999


@_with_temp_env
def test_remote_price_change_sub_and_gift_dedupe(_tmp: str) -> None:
    client = srv.app.test_client()

    # Update Flask Tier 1 sub price remotely (e.g. F2 or remote web settings panel -> $5.99)
    r_cfg = client.post("/api/earnings", json={"pricing": {"twitch_sub_tier1_cents": 599}})
    assert r_cfg.status_code == 200 and r_cfg.get_json()["pricing"]["twitch_sub_tier1_cents"] == 599

    # Case A: Companion omits cents on tier-priced UDP event -> Flask uses 599 and dedupes with HTTP
    r_http = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "RemoteFanA",
        "tier": "Tier 1",
    })
    assert r_http.status_code == 200 and r_http.get_json()["twitch_cents"] == 599
    r_udp = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "sub",
        "username": "RemoteFanA",
        "tier": "Tier 1",
        "source": "udp",
    })
    assert r_udp.status_code == 200
    assert r_udp.get_json()["deduped"] is True
    assert r_udp.get_json()["twitch_cents"] == 599

    # Case B1: Stale companion UDP arrives FIRST with old 499 cents, HTTP follows with 599 -> merges & converges to 599
    client.post("/api/earnings/reset", json={})
    r_stale_udp = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "sub",
        "username": "RemoteFanB",
        "tier": "Tier 1",
        "cents": 499,
        "source": "udp",
    })
    assert r_stale_udp.status_code == 200 and r_stale_udp.get_json()["twitch_cents"] == 499
    r_http_b = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "RemoteFanB",
        "tier": "Tier 1",
    })
    assert r_http_b.status_code == 200
    assert r_http_b.get_json()["deduped"] is True
    assert r_http_b.get_json()["twitch_cents"] == 599

    # Case B2: HTTP arrives FIRST (599), stale companion UDP arrives SECOND (cents=499) -> dedupes, stays 599
    client.post("/api/earnings/reset", json={})
    client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "RemoteFanC",
        "tier": "Tier 1",
    })
    r_stale_udp2 = client.post("/api/earnings/event", json={
        "platform": "twitch",
        "kind": "sub",
        "username": "RemoteFanC",
        "tier": "Tier 1",
        "cents": 499,
        "source": "udp",
    })
    assert r_stale_udp2.status_code == 200
    assert r_stale_udp2.get_json()["deduped"] is True
    assert r_stale_udp2.get_json()["twitch_cents"] == 599

    # Mixed tiers STILL do not merge even under updated pricing (Tier 1 599 + Tier 3 2499 = 3098)
    r_t3 = client.post("/api/donation/subscription", json={
        "platform": "twitch",
        "username": "RemoteFanC",
        "tier": "Tier 3",
    })
    assert r_t3.status_code == 200
    assert r_t3.get_json()["deduped"] is False
    assert r_t3.get_json()["twitch_cents"] == 599 + 2499


@_with_temp_env
def test_delayed_pending_ops_udp_replay_dedupes_via_event_ts(_tmp: str) -> None:
    t0 = 1_796_560_000.0

    # t=1000: HTTP $5 Super Chat for Alice + later Bob $2 Super Chat at t=1040
    s1 = et.record_event("youtube", "superchat", "Alice", cents=500, source="http", now_ts=t0)
    assert s1["total_cents"] == 500
    s2 = et.record_event("youtube", "superchat", "Bob", cents=200, source="http", now_ts=t0 + 40.0)
    assert s2["total_cents"] == 700

    # t=1120 (2 minutes later): Delayed pending_ops UDP replay for Alice $5 arrives with event_ts=t0+0.5
    s_delayed = et.record_event(
        "youtube",
        "superchat",
        "Alice",
        cents=500,
        source="udp",
        now_ts=t0 + 120.0,
        event_ts=t0 + 0.5,
    )
    assert s_delayed["deduped"] is True
    assert s_delayed["total_cents"] == 700

    # Same delayed replay protection for Twitch 5-sub gift bomb arriving 2 minutes late
    et.reset_month(now_ts=t0 + 200.0)
    et.record_event("twitch", "gifted_subs", "BombUser", count=5, source="http", now_ts=t0 + 200.0)
    et.record_event("twitch", "cheer", "SomeoneElse", cents=100, source="http", now_ts=t0 + 250.0)
    g_delayed = et.record_event(
        "twitch",
        "gifted_subs",
        "BombUser",
        count=5,
        source="udp",
        now_ts=t0 + 320.0,
        event_ts=t0 + 201.0,
    )
    assert g_delayed["deduped"] is True
    assert g_delayed["total_cents"] == 2495 + 100

    # A genuinely NEW $5 Super Chat from Alice at t=1120 (event_ts=t0+120) IS counted
    s_new = et.record_event(
        "youtube",
        "superchat",
        "Alice",
        cents=500,
        source="udp",
        now_ts=t0 + 330.0,
        event_ts=t0 + 330.0,
    )
    assert s_new["deduped"] is False
    assert s_new["total_cents"] == 2495 + 100 + 500

    # Also verify Flask /api/earnings/event forwards event_ts end-to-end
    client = srv.app.test_client()
    client.post("/api/earnings/reset", json={})
    import time as _time
    orig_t = _time.time()
    et.record_event("youtube", "superchat", "HttpFirst", cents=800, source="http", now_ts=orig_t - 90.0)
    r_api_delayed = client.post("/api/earnings/event", json={
        "platform": "youtube",
        "kind": "superchat",
        "username": "HttpFirst",
        "cents": 800,
        "source": "udp",
        "event_ts": orig_t - 89.0,
    })
    assert r_api_delayed.status_code == 200
    assert r_api_delayed.get_json()["deduped"] is True
    assert r_api_delayed.get_json()["total_cents"] == 800


def main() -> int:
    tests = [
        test_donor_points_1_to_10_rates,
        test_donor_points_custom_ratio,
        test_legacy_gift_sub_defaults_scale_and_persist,
        test_currency_parsing,
        test_monthly_top3_goal_reset_and_rollover,
        test_cross_source_deduplication,
        test_flask_endpoints,
        test_twitch_gift_bomb_no_double_count,
        test_same_user_multiple_donations_within_20s,
        test_client_op_id_idempotency,
        test_youtube_gift_count_awards_scaled_points,
        test_plain_subscription_endpoint_and_dedupe,
        test_mixed_tier_gifts_and_subs_within_20s,
        test_multi_month_subs_use_paid_months_not_streak,
        test_remote_price_change_sub_and_gift_dedupe,
        test_delayed_pending_ops_udp_replay_dedupes_via_event_ts,
    ]
    failed = 0
    for fn in tests:
        try:
            fn()
            print(f"ok   {fn.__name__}")
        except Exception as e:
            failed += 1
            print(f"FAIL {fn.__name__}: {e}")
    if failed:
        print(f"{failed} test(s) failed")
        return 1
    print("all passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
