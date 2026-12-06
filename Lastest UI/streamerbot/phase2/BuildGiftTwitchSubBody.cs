// Streamer.bot inline C# — Twitch Gift Subscription (single) → /api/donation/gift-membership (R6a).
// Credits recipientUserName. Writes donation_gift_body.json for curl.

using System;
using System.IO;
using System.Text;

public class CPHInline
{
    const string BODY_FILE = @"C:\Users\dalto\Documents\My Games\SPD\march26 mod\shattered-pixel-dungeon-qol\Lastest UI\donation_gift_body.json";

    public bool Execute()
    {
        string user = "";
        CPH.TryGetArg("recipientUserName", out user);

        string gifter = "";
        if (!CPH.TryGetArg("userName", out gifter) || string.IsNullOrWhiteSpace(gifter))
            CPH.TryGetArg("gifterUserName", out gifter);

        string tier = "";
        CPH.TryGetArg("tier", out tier);

        bool isSub = ArgBool("isSubscribed");
        bool isMember = ArgBool("userIsSponsor");

        WriteGiftJson(user, gifter, tier, isSub, isMember);
        return true;
    }

    void WriteGiftJson(string user, string gifter, string tier, bool isSub, bool isMember)
    {
        var sb = new StringBuilder();
        sb.Append("{");
        sb.Append("\"platform\":\"twitch\",");
        if (!string.IsNullOrWhiteSpace(gifter))
            sb.Append("\"gifter\":\"").Append(JsonEsc(gifter)).Append("\",");
        sb.Append("\"username\":\"").Append(JsonEsc(user)).Append("\",");
        sb.Append("\"tier\":\"").Append(JsonEsc(tier)).Append("\",");
        sb.Append("\"isSubscribed\":").Append(isSub ? "true" : "false").Append(",");
        sb.Append("\"userIsSponsor\":").Append(isMember ? "true" : "false");
        sb.Append("}");
        try { File.WriteAllText(BODY_FILE, sb.ToString()); } catch (Exception ex) { CPH.LogInfo("BuildGiftTwitchSubBody: " + ex.Message); }
    }

    bool ArgBool(string name)
    {
        string v = null;
        if (!CPH.TryGetArg(name, out v) || string.IsNullOrWhiteSpace(v))
            return false;
        v = v.Trim().ToLowerInvariant();
        return v == "true" || v == "1" || v == "yes";
    }

    static string JsonEsc(string s)
    {
        if (string.IsNullOrEmpty(s)) return "";
        return s.Replace("\\", "\\\\").Replace("\"", "\\\"")
            .Replace("\r", "\\r").Replace("\n", "\\n").Replace("\t", "\\t");
    }
}
