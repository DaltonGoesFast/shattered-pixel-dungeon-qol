// Streamer.bot inline C# — Plain Twitch Sub/Resub or YouTube New Sponsor -> /api/donation/subscription (C02).
// Writes donation_sub_body.json for curl so plain subs/memberships count toward monthly earnings even if the companion app is closed.

using System;
using System.IO;
using System.Text;

public class CPHInline
{
    const string BODY_FILE = @"C:\Users\dalto\Documents\My Games\SPD\march26 mod\shattered-pixel-dungeon-qol\Lastest UI\donation_sub_body.json";

    public bool Execute()
    {
        string platform = NormalizePlatform(FirstArg("eventSource", "commandSource", "platform"));
        if (string.IsNullOrWhiteSpace(platform))
            platform = "twitch";
        string kind = (platform == "youtube") ? "membership" : "sub";

        string user = FirstArg("userName", "user", "displayName");
        string tier = FirstArg("tier", "subTier");
        string streakRaw = FirstArg("cumulativeMonths", "months");
        int months = 1;
        if (!string.IsNullOrWhiteSpace(streakRaw))
            int.TryParse(streakRaw.Trim(), out months);
        if (months < 1) months = 1;

        string paidMonthsRaw = FirstArg(
            "paidMonths",
            "paid_months",
            "multiMonthDuration",
            "multi_month_duration",
            "durationMonths",
            "duration_months",
            "monthsPaid"
        );
        int paidMonths = 1;
        if (!string.IsNullOrWhiteSpace(paidMonthsRaw))
            int.TryParse(paidMonthsRaw.Trim(), out paidMonths);
        if (paidMonths < 1) paidMonths = 1;
        if (paidMonths > 24) paidMonths = 24;

        var sb = new StringBuilder(256);
        sb.Append("{");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"kind\":\"").Append(JsonEsc(kind)).Append("\",");
        sb.Append("\"username\":\"").Append(JsonEsc(user)).Append("\",");
        sb.Append("\"tier\":\"").Append(JsonEsc(tier)).Append("\",");
        sb.Append("\"months\":").Append(months).Append(",");
        sb.Append("\"paid_months\":").Append(paidMonths);
        sb.Append("}");

        try
        {
            File.WriteAllText(BODY_FILE, sb.ToString());
        }
        catch (Exception ex)
        {
            CPH.LogInfo("BuildSubMembershipBody: " + ex.Message);
        }
        return true;
    }

    static string NormalizePlatform(string raw)
    {
        if (string.IsNullOrWhiteSpace(raw))
            return "";
        string p = raw.Trim().ToLowerInvariant();
        if (p.IndexOf("youtube") >= 0 || p == "yt")
            return "youtube";
        if (p.IndexOf("twitch") >= 0 || p == "tw")
            return "twitch";
        return p;
    }

    string FirstArg(params string[] names)
    {
        foreach (string n in names)
        {
            string v = null;
            if (CPH.TryGetArg(n, out v) && !string.IsNullOrWhiteSpace(v))
                return v.Trim();
        }
        return "";
    }

    static string JsonEsc(string s)
    {
        if (string.IsNullOrEmpty(s)) return "";
        return s.Replace("\\", "\\\\").Replace("\"", "\\\"")
            .Replace("\r", "\\r").Replace("\n", "\\n").Replace("\t", "\\t");
    }
}
