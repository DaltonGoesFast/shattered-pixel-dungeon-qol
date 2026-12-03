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

    # 3) UDP arrives first with formatted amount, HTTP arrives 1s later with exact USD cents -> merges & adjusts
    s4 = et.record_event("youtube", "superchat", "Bob", raw_amount="$10.00", source="udp", now_ts=ts + 5.0)
    assert s4["deduped"] is False and s4["total_cents"] == 1800
    s5 = et.record_event("youtube", "superchat", "Bob", cents=1005, source="http", now_ts=ts + 6.0)
    assert s5["deduped"] is True and s5["total_cents"] == 1805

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
    assert r_gm.get_json()["pointsAdded"] == 5000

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


def main() -> int:
    tests = [
        test_donor_points_1_to_10_rates,
        test_donor_points_custom_ratio,
        test_currency_parsing,
        test_monthly_top3_goal_reset_and_rollover,
        test_cross_source_deduplication,
        test_flask_endpoints,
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
