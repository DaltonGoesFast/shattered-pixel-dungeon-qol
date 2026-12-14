// SPD Stream Ecosystem 2.0 — Streamer.bot Action 1: Inbound Event Forwarder
// Wire Contract: docs/WIRE_CONTRACT.md §2.1 (ws://127.0.0.1:5000/ws/streamerbot)
//
// Thin transport pipe ONLY:
// - ZERO economy logic, ZERO cooldowns, ZERO curl.exe, ZERO temp body files, ZERO UDP.
// - Uses Streamer.bot's Custom WebSocket Client (default index 0 -> ws://127.0.0.1:5000/ws/streamerbot)
//   with auto-connect/auto-reconnect enabled in Servers/Clients -> WebSocket Clients.
// - No external NuGet / Newtonsoft dependencies (compiles with default .NET framework refs).

using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

public class CPHInline
{
    private const int DEFAULT_WS_CLIENT_INDEX = 0;
    private const string CLIENT_VERSION = "1.0.x";

    public bool Execute()
    {
        int clientIndex = ArgInt("hubWsClientIndex", DEFAULT_WS_CLIENT_INDEX);

        string triggerName = FirstArg("triggerName", "eventName").Trim();
        string triggerCategory = FirstArg("triggerCategory").Trim();
        string eventSource = FirstArg("eventSource", "commandSource", "platform").Trim();
        string trigLower = triggerName.ToLowerInvariant();
        string catLower = triggerCategory.ToLowerInvariant();
        string srcLower = eventSource.ToLowerInvariant();

        string msgType;
        string payloadJson;

        // 1. WebSocket Client Connected -> send v2 hello handshake
        if (catLower.Contains("websocket") || srcLower.Contains("websocket")
            || trigLower == "open" || trigLower == "connected" || trigLower == "websocketclientopen"
            || trigLower == "hello")
        {
            msgType = "hello";
            payloadJson = BuildHelloPayload();
        }
        // 2. Native Polls (Twitch Poll Created/Updated/Completed/Terminated, YouTube Poll Started/Updated/Closed)
        else if (trigLower.Contains("poll created") || trigLower.Contains("poll started")
                 || trigLower == "twitchpollcreated" || trigLower == "youtubepollstarted")
        {
            string platform = ResolvePollPlatform(eventSource, triggerName, catLower);
            msgType = "poll_status";
            payloadJson = BuildPollStatusPayload(platform, "created");
        }
        else if (trigLower.Contains("poll updated")
                 || trigLower == "twitchpollupdated" || trigLower == "youtubepollupdated")
        {
            string platform = ResolvePollPlatform(eventSource, triggerName, catLower);
            msgType = "poll_update";
            payloadJson = BuildPollEventPayload(platform, "active", true);
            if (payloadJson == null)
                return true;
        }
        else if (trigLower.Contains("poll completed") || trigLower.Contains("poll closed")
                 || trigLower.Contains("poll terminated") || trigLower.Contains("poll archived")
                 || trigLower == "twitchpollcompleted" || trigLower == "twitchpollterminated"
                 || trigLower == "twitchpollarchived" || trigLower == "youtubepollclosed")
        {
            string platform = ResolvePollPlatform(eventSource, triggerName, catLower);
            string pollStatus = "completed";
            if (trigLower.Contains("terminated"))
                pollStatus = "terminated";
            else if (trigLower.Contains("archived"))
                pollStatus = "archived";
            msgType = "poll_result";
            payloadJson = BuildPollEventPayload(platform, pollStatus, false);
            if (payloadJson == null)
                return true;
        }
        // 3. Passive Viewer Earning (Present Viewers batch)
        else if (trigLower.Contains("present") || HasArg("users") || HasArg("presentUserName"))
        {
            msgType = "passive_earn_batch";
            payloadJson = BuildPassiveEarnPayload(NormalizePlatform(eventSource, catLower));
            if (payloadJson == null)
                return true;
        }
        // 4. Stream Lifecycle (Stream Online/Offline, YouTube Broadcast Started/Ended)
        else if (trigLower.Contains("stream online") || trigLower.Contains("broadcast started")
                 || trigLower.Contains("stream offline") || trigLower.Contains("broadcast ended")
                 || trigLower == "twitchstreamonline" || trigLower == "twitchstreamoffline"
                 || trigLower == "youtubebroadcaststarted" || trigLower == "youtubebroadcastended")
        {
            bool isOnline = trigLower.Contains("online") || trigLower.Contains("started");
            string platform = NormalizePlatform(eventSource, catLower);
            if (string.IsNullOrEmpty(platform))
                platform = "all";
            msgType = "stream_lifecycle";
            payloadJson = BuildStreamLifecyclePayload(isOnline ? "online" : "offline", platform);
        }
        // 5. First Words (Twitch / YouTube) -> chat_message with is_first_words=true
        //    (message is intentionally blank so Chat Message owns command dispatch without duplicates)
        else if (trigLower.Contains("first word"))
        {
            string platform = NormalizePlatform(eventSource, catLower);
            msgType = "chat_message";
            payloadJson = BuildChatMessagePayload(platform, true);
        }
        // 6. Chat Messages (Twitch Chat Message / YouTube Message)
        else if (trigLower == "chat message" || trigLower == "message"
                 || trigLower == "twitchchatmessage" || trigLower == "youtubemessage")
        {
            string platform = NormalizePlatform(eventSource, catLower);
            msgType = "chat_message";
            payloadJson = BuildChatMessagePayload(platform, false);
        }
        // 7. Donations & Paid Support (Super Chat, Cheer, Sub, ReSub, GiftSub, GiftBomb, YT Member/Gift)
        else if (trigLower.Contains("super chat") || trigLower.Contains("superchat") || HasArg("microAmount"))
        {
            msgType = "donation_event";
            payloadJson = BuildSuperChatPayload();
        }
        else if (trigLower.Contains("cheer") || (HasArg("bits") && ArgInt("bits", 0) > 0))
        {
            msgType = "donation_event";
            payloadJson = BuildCheerPayload();
        }
        else if (trigLower.Contains("gift bomb") || trigLower.Contains("community sub")
                 || trigLower == "twitchgiftbomb")
        {
            msgType = "donation_event";
            payloadJson = BuildGiftedSubsPayload("twitch", true);
        }
        else if (trigLower.Contains("membership gift") || trigLower.Contains("gift membership")
                 || trigLower == "youtubemembershipgift")
        {
            msgType = "donation_event";
            payloadJson = BuildGiftedSubsPayload("youtube", true);
        }
        else if (trigLower.Contains("gift sub") || trigLower == "twitchgiftsub")
        {
            // Avoid double-counting when TwitchGiftBomb already reports the full batch.
            if (ArgBool("fromSubBomb") || ArgBool("isFromSubBomb"))
                return true;
            msgType = "donation_event";
            payloadJson = BuildGiftedSubsPayload("twitch", false);
        }
        else if (trigLower.Contains("resub"))
        {
            msgType = "donation_event";
            payloadJson = BuildSubOrMembershipPayload("twitch", "resub");
        }
        else if (trigLower.Contains("new sponsor") || trigLower.Contains("member milestone")
                 || trigLower.Contains("membership") || trigLower == "youtubenewsponsor"
                 || trigLower == "youtubemembermilestone")
        {
            msgType = "donation_event";
            payloadJson = BuildSubOrMembershipPayload("youtube", "membership");
        }
        else if (trigLower == "subscription" || trigLower == "sub" || trigLower == "twitchsub")
        {
            msgType = "donation_event";
            payloadJson = BuildSubOrMembershipPayload("twitch", "sub");
        }
        // 8. Community Events (Twitch Follow, YouTube New Subscriber, Twitch Channel Points)
        else if (trigLower.Contains("reward redemption") || HasArg("rewardId") || HasArg("rewardName"))
        {
            msgType = "community_event";
            payloadJson = BuildCommunityPayload("twitch", "channel_points");
        }
        else if (trigLower.Contains("new subscriber") || trigLower == "youtubenewsubscriber")
        {
            msgType = "community_event";
            payloadJson = BuildCommunityPayload("youtube", "youtube_subscriber");
        }
        else if (trigLower.Contains("follow") || trigLower == "twitchfollow")
        {
            msgType = "community_event";
            payloadJson = BuildCommunityPayload("twitch", "follow");
        }
        else
        {
            // Fallback: if a message arg exists, forward as chat_message; otherwise ignore cleanly.
            if (HasArg("rawMessage") || HasArg("message"))
            {
                msgType = "chat_message";
                payloadJson = BuildChatMessagePayload(NormalizePlatform(eventSource, catLower), false);
            }
            else
            {
                CPH.LogDebug("SPD2 HubInboundForwarder: ignoring unmapped trigger '" + triggerName + "' (" + triggerCategory + ")");
                return true;
            }
        }

        string envelope = BuildEnvelope(msgType, payloadJson);
        return SendToHub(clientIndex, msgType, envelope);
    }

    private bool SendToHub(int clientIndex, string msgType, string envelopeJson)
    {
        try
        {
            if (!CPH.WebsocketIsConnected(clientIndex))
            {
                CPH.WebsocketConnect(clientIndex);
                if (!CPH.WebsocketIsConnected(clientIndex))
                {
                    CPH.LogWarn("SPD2 HubInboundForwarder: WebSocket client #" + clientIndex
                        + " is disconnected; could not forward '" + msgType + "'.");
                    return false;
                }
            }

            CPH.WebsocketSend(envelopeJson, clientIndex);
            return true;
        }
        catch (Exception ex)
        {
            CPH.LogError("SPD2 HubInboundForwarder: WebsocketSend failed for '" + msgType + "': " + ex.Message);
            return false;
        }
    }

    private static string BuildEnvelope(string type, string payloadJson)
    {
        long ts = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        var sb = new StringBuilder(payloadJson.Length + 64);
        sb.Append("{\"v\":2,\"type\":\"").Append(JsonEsc(type))
          .Append("\",\"ts\":").Append(ts)
          .Append(",\"payload\":").Append(payloadJson).Append("}");
        return sb.ToString();
    }

    private static string BuildHelloPayload()
    {
        return "{\"client\":\"streamerbot\",\"version\":\"" + JsonEsc(CLIENT_VERSION)
            + "\",\"capabilities\":[\"chat_reply\",\"tts_speak\",\"poll_create\",\"poll_end\"]}";
    }

    private string ResolvePollPlatform(string eventSource, string triggerName, string catLower)
    {
        string plat = NormalizePlatform(eventSource, catLower);
        if (string.IsNullOrEmpty(plat))
            plat = NormalizePlatform(triggerName, catLower);
        if (string.IsNullOrEmpty(plat))
        {
            if (HasArg("poll.question") || HasArg("poll.option0.text") || HasArg("poll.options.0.text"))
                plat = "youtube";
            else
                plat = "twitch";
        }
        return plat;
    }

    private string BuildPollStatusPayload(string platform, string status)
    {
        string title = FirstArg("poll.question", "poll.Title", "poll.title", "pollTitle", "title");
        string platformPollId = FirstArg("poll.Id", "poll.id", "pollId");
        var sb = new StringBuilder(192);
        sb.Append("{");
        sb.Append("\"poll_id\":null,");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"status\":\"").Append(JsonEsc(status)).Append("\",");
        sb.Append("\"platform_poll_id\":\"").Append(JsonEsc(platformPollId)).Append("\",");
        sb.Append("\"title\":\"").Append(JsonEsc(title)).Append("\",");
        sb.Append("\"error\":\"\"");
        sb.Append("}");
        return sb.ToString();
    }

    private string BuildPollEventPayload(string platform, string status, bool requireChoices)
    {
        string title = FirstArg("poll.question", "poll.Title", "poll.title", "pollTitle", "title");
        string platformPollId = FirstArg("poll.Id", "poll.id", "pollId");
        bool youtube = (platform == "youtube");

        var seen = new Dictionary<string, bool>(StringComparer.OrdinalIgnoreCase);
        var choicesJson = new StringBuilder(256);
        choicesJson.Append("[");
        int count = 0;
        int sumVotes = 0;

        for (int i = 0; i < 5; i++)
        {
            string text = youtube ? PollYoutubeText(i) : PollTwitchText(i);
            if (string.IsNullOrWhiteSpace(text))
                continue;
            string cleanText = text.Trim();
            if (seen.ContainsKey(cleanText))
                continue;
            seen[cleanText] = true;

            int votes = youtube ? PollYoutubeVotes(i) : PollTwitchVotes(i);
            if (votes < 0) votes = 0;
            sumVotes += votes;

            if (count > 0) choicesJson.Append(",");
            choicesJson.Append("{\"text\":\"").Append(JsonEsc(cleanText))
                       .Append("\",\"votes\":").Append(votes).Append("}");
            count++;
        }
        choicesJson.Append("]");

        if (requireChoices && count < 2)
            return null;

        int reportedTotal = ArgInt("poll.totalVotes", ArgInt("poll.TotalVotes", ArgInt("poll.votes", -1)));
        int totalVotes = reportedTotal >= 0 ? Math.Max(reportedTotal, sumVotes) : sumVotes;

        var sb = new StringBuilder(choicesJson.Length + 192);
        sb.Append("{");
        sb.Append("\"poll_id\":null,");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"platform_poll_id\":\"").Append(JsonEsc(platformPollId)).Append("\",");
        sb.Append("\"title\":\"").Append(JsonEsc(title)).Append("\",");
        sb.Append("\"status\":\"").Append(JsonEsc(status)).Append("\",");
        sb.Append("\"total_votes\":").Append(totalVotes).Append(",");
        sb.Append("\"choices\":").Append(choicesJson.ToString());
        sb.Append("}");
        return sb.ToString();
    }

    private string PollYoutubeText(int i)
    {
        return FirstArg(
            "poll.option" + i + ".text",
            "poll.option" + i + ".title",
            "poll.options." + i + ".text"
        );
    }

    private int PollYoutubeVotes(int i)
    {
        return ArgInt("poll.option" + i + ".votes", ArgInt("poll.options." + i + ".votes", 0));
    }

    private string PollTwitchText(int i)
    {
        // Streamer.bot Twitch poll triggers expose 1-based choice1..choice5 in practice,
        // with fallback to 0-based choice0..choice4.
        string t = FirstArg(
            "poll.choice" + (i + 1) + ".title",
            "poll.choice" + (i + 1) + ".text"
        );
        if (!string.IsNullOrWhiteSpace(t))
            return t;
        return FirstArg(
            "poll.choice" + i + ".title",
            "poll.choice" + i + ".text"
        );
    }

    private int PollTwitchVotes(int i)
    {
        int n = ArgInt("poll.choice" + (i + 1) + ".totalVotes", ArgInt("poll.choice" + (i + 1) + ".votes", -1));
        if (n >= 0)
            return n;
        return ArgInt("poll.choice" + i + ".totalVotes", ArgInt("poll.choice" + i + ".votes", 0));
    }

    private string BuildChatMessagePayload(string platform, bool isFirstWords)
    {
        if (string.IsNullOrEmpty(platform))
            platform = "twitch";

        string displayName = FirstArg("userName", "displayName", "user");
        string username = FirstArg("userName", "user", "displayName");
        string userId = FirstArg("userId", "authorChannelId", "user.id");
        string message = isFirstWords ? "" : FirstArg("rawMessage", "message", "rawInput", "msg");
        string msgId = FirstArg("msgId", "messageId", "id");

        bool isMod = ArgBool("isModerator") || ArgBool("userIsModerator") || ArgBool("isMod");
        bool isBroadcaster = ArgBool("isBroadcaster") || ArgBool("userIsOwner");
        bool isSub = ArgBool("isSubscribed") || ArgBool("userIsSponsor") || ArgBool("isMember");

        var sb = new StringBuilder(256);
        sb.Append("{");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"username\":\"").Append(JsonEsc(username)).Append("\",");
        sb.Append("\"display_name\":\"").Append(JsonEsc(displayName)).Append("\",");
        sb.Append("\"user_id\":\"").Append(JsonEsc(userId)).Append("\",");
        sb.Append("\"message\":\"").Append(JsonEsc(message)).Append("\",");
        sb.Append("\"is_first_words\":").Append(isFirstWords ? "true" : "false").Append(",");
        sb.Append("\"is_mod\":").Append(isMod ? "true" : "false").Append(",");
        sb.Append("\"is_broadcaster\":").Append(isBroadcaster ? "true" : "false").Append(",");
        sb.Append("\"is_subscriber\":").Append(isSub ? "true" : "false").Append(",");
        sb.Append("\"message_id\":\"").Append(JsonEsc(msgId)).Append("\"");
        sb.Append("}");
        return sb.ToString();
    }

    private string BuildSuperChatPayload()
    {
        string user = FirstArg("userName", "user", "displayName");
        string message = FirstArg("message", "comment", "rawMessage", "msg");
        long micro = ArgLong("microAmount", 0);
        int amountCents = micro > 0
            ? (int)Math.Round(micro / 10000.0, MidpointRounding.AwayFromZero)
            : ParseCurrencyToCents(FirstArg("amount", "amountFormatted"));
        string eventId = ResolveEventId("youtube", "superchat");

        return BuildDonationJson("youtube", "superchat", user, amountCents, 1, "", 0, 0, message, eventId);
    }

    private string BuildCheerPayload()
    {
        string user = FirstArg("userName", "user", "displayName");
        string message = FirstArg("message", "rawMessage", "msg");
        int bits = ArgInt("bits", ArgInt("bitsAmount", 0));
        // Wire contract §2.1: 1 bit = 1 cent.
        int amountCents = bits;
        string eventId = ResolveEventId("twitch", "cheer");

        return BuildDonationJson("twitch", "cheer", user, amountCents, 1, "", 0, bits, message, eventId);
    }

    private string BuildSubOrMembershipPayload(string platform, string kind)
    {
        string user = FirstArg("userName", "user", "displayName");
        string tier = NormalizeTier(FirstArg("tier", "subTier", "levelName"));
        int months = ArgInt("cumulativeMonths", ArgInt("months", ArgInt("multiMonthDuration", 1)));
        if (months < 1) months = 1;
        string message = FirstArg("rawInput", "message", "comment", "msg");
        string eventId = ResolveEventId(platform, kind);

        return BuildDonationJson(platform, kind, user, 0, 1, tier, months, 0, message, eventId);
    }

    private string BuildGiftedSubsPayload(string platform, bool isBatch)
    {
        string kind = (platform == "youtube") ? "gifted_membership" : "gifted_subs";
        string gifter = FirstArg("gifterUserName", "userName", "user", "displayName");
        string tier = NormalizeTier(FirstArg("tier", "subTier", "levelName"));
        int count = isBatch
            ? ArgInt("totalGifts", ArgInt("gifts", ArgInt("count", 1)))
            : ArgInt("count", 1);
        if (count < 1) count = 1;
        string message = FirstArg("message", "msg");
        string eventId = ResolveEventId(platform, kind);

        return BuildDonationJson(platform, kind, gifter, 0, count, tier, 0, 0, message, eventId);
    }

    private static string BuildDonationJson(
        string platform, string kind, string username, int amountCents,
        int count, string tier, int months, int bits, string message, string eventId)
    {
        var sb = new StringBuilder(256);
        sb.Append("{");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"kind\":\"").Append(JsonEsc(kind)).Append("\",");
        sb.Append("\"username\":\"").Append(JsonEsc(username)).Append("\",");
        sb.Append("\"amount_cents\":").Append(amountCents).Append(",");
        sb.Append("\"count\":").Append(count).Append(",");
        sb.Append("\"tier\":\"").Append(JsonEsc(tier)).Append("\",");
        sb.Append("\"months\":").Append(months).Append(",");
        sb.Append("\"bits\":").Append(bits).Append(",");
        sb.Append("\"message\":\"").Append(JsonEsc(message)).Append("\",");
        sb.Append("\"event_id\":\"").Append(JsonEsc(eventId)).Append("\"");
        sb.Append("}");
        return sb.ToString();
    }

    private string BuildCommunityPayload(string platform, string kind)
    {
        string user = FirstArg("userName", "user", "displayName");
        string rewardTitle = (kind == "channel_points") ? FirstArg("rewardName", "rewardTitle") : "";
        string rewardId = (kind == "channel_points") ? FirstArg("rewardId") : "";
        string input = (kind == "channel_points") ? FirstArg("rawInput", "input", "userInput") : "";
        string eventId = ResolveEventId(platform, kind);

        var sb = new StringBuilder(256);
        sb.Append("{");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"kind\":\"").Append(JsonEsc(kind)).Append("\",");
        sb.Append("\"username\":\"").Append(JsonEsc(user)).Append("\",");
        sb.Append("\"reward_title\":\"").Append(JsonEsc(rewardTitle)).Append("\",");
        sb.Append("\"reward_id\":\"").Append(JsonEsc(rewardId)).Append("\",");
        sb.Append("\"input\":\"").Append(JsonEsc(input)).Append("\",");
        sb.Append("\"event_id\":\"").Append(JsonEsc(eventId)).Append("\"");
        sb.Append("}");
        return sb.ToString();
    }

    private string BuildPassiveEarnPayload(string platform)
    {
        if (string.IsNullOrEmpty(platform))
            platform = "twitch";

        var seen = new Dictionary<string, bool>(StringComparer.OrdinalIgnoreCase);
        var usernames = new List<string>();

        List<Dictionary<string, object>> users;
        if (CPH.TryGetArg("users", out users) && users != null && users.Count > 0)
        {
            foreach (var u in users)
            {
                string name = ExtractDictUserName(u);
                if (!string.IsNullOrWhiteSpace(name) && !seen.ContainsKey(name))
                {
                    seen[name] = true;
                    usernames.Add(name);
                }
            }
        }
        else
        {
            string single = FirstArg("presentUserName", "userName", "user");
            if (!string.IsNullOrWhiteSpace(single) && !seen.ContainsKey(single))
            {
                seen[single] = true;
                usernames.Add(single);
            }
        }

        if (usernames.Count == 0)
            return null;

        var sb = new StringBuilder(usernames.Count * 16 + 48);
        sb.Append("{\"platform\":\"").Append(JsonEsc(platform)).Append("\",\"usernames\":[");
        for (int i = 0; i < usernames.Count; i++)
        {
            if (i > 0) sb.Append(",");
            sb.Append("\"").Append(JsonEsc(usernames[i])).Append("\"");
        }
        sb.Append("]}");
        return sb.ToString();
    }

    private static string BuildStreamLifecyclePayload(string state, string platform)
    {
        return "{\"state\":\"" + JsonEsc(state) + "\",\"platform\":\"" + JsonEsc(platform) + "\"}";
    }

    private string ResolveEventId(string platform, string kind)
    {
        string raw = FirstArg("redemptionId", "eventId", "msgId", "messageId", "id");
        if (!string.IsNullOrWhiteSpace(raw))
            return raw;
        return platform + "-" + kind + "-" + Guid.NewGuid().ToString("N").Substring(0, 12);
    }

    private static string ExtractDictUserName(Dictionary<string, object> u)
    {
        if (u == null) return "";
        object v;
        if (u.TryGetValue("userName", out v) && v != null && !string.IsNullOrWhiteSpace(v.ToString()))
            return v.ToString().Trim();
        if (u.TryGetValue("login", out v) && v != null && !string.IsNullOrWhiteSpace(v.ToString()))
            return v.ToString().Trim();
        if (u.TryGetValue("display", out v) && v != null && !string.IsNullOrWhiteSpace(v.ToString()))
            return v.ToString().Trim();
        return "";
    }

    private static string NormalizePlatform(string source, string categoryLower)
    {
        string combined = ((source ?? "") + " " + (categoryLower ?? "")).ToLowerInvariant();
        if (combined.Contains("youtube") || combined == "yt")
            return "youtube";
        if (combined.Contains("twitch") || combined == "tw")
            return "twitch";
        return "";
    }

    private static string NormalizeTier(string raw)
    {
        if (string.IsNullOrWhiteSpace(raw))
            return "";
        string t = raw.Trim().ToLowerInvariant();
        if (t == "1000" || t == "tier 1" || t == "tier1" || t == "prime" || t == "1")
            return "1";
        if (t == "2000" || t == "tier 2" || t == "tier2" || t == "2")
            return "2";
        if (t == "3000" || t == "tier 3" || t == "tier3" || t == "3")
            return "3";
        return raw.Trim();
    }

    private static int ParseCurrencyToCents(string raw)
    {
        if (string.IsNullOrWhiteSpace(raw))
            return 0;
        var cleaned = new StringBuilder(raw.Length);
        foreach (char c in raw)
        {
            if (char.IsDigit(c) || c == '.')
                cleaned.Append(c);
        }
        decimal dollars;
        if (decimal.TryParse(cleaned.ToString(), NumberStyles.AllowDecimalPoint, CultureInfo.InvariantCulture, out dollars))
            return (int)Math.Round(dollars * 100m, MidpointRounding.AwayFromZero);
        return 0;
    }

    private bool HasArg(string name)
    {
        object val;
        return CPH.TryGetArg(name, out val) && val != null && !string.IsNullOrWhiteSpace(val.ToString());
    }

    private string FirstArg(params string[] names)
    {
        foreach (string n in names)
        {
            string v = null;
            if (CPH.TryGetArg(n, out v) && !string.IsNullOrWhiteSpace(v))
                return v.Trim();
        }
        return "";
    }

    private int ArgInt(string name, int fallback)
    {
        string v = null;
        if (!CPH.TryGetArg(name, out v) || string.IsNullOrWhiteSpace(v))
            return fallback;
        int parsed;
        return int.TryParse(v.Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out parsed) ? parsed : fallback;
    }

    private long ArgLong(string name, long fallback)
    {
        string v = null;
        if (!CPH.TryGetArg(name, out v) || string.IsNullOrWhiteSpace(v))
            return fallback;
        long parsed;
        return long.TryParse(v.Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out parsed) ? parsed : fallback;
    }

    private bool ArgBool(string name)
    {
        string v = null;
        if (!CPH.TryGetArg(name, out v) || string.IsNullOrWhiteSpace(v))
            return false;
        v = v.Trim().ToLowerInvariant();
        return v == "true" || v == "1" || v == "yes";
    }

    private static string JsonEsc(string s)
    {
        if (string.IsNullOrEmpty(s))
            return "";
        var sb = new StringBuilder(s.Length + 8);
        foreach (char c in s)
        {
            switch (c)
            {
                case '\\': sb.Append("\\\\"); break;
                case '"':  sb.Append("\\\""); break;
                case '\r': sb.Append("\\r"); break;
                case '\n': sb.Append("\\n"); break;
                case '\t': sb.Append("\\t"); break;
                default:
                    if (c < 0x20)
                        sb.Append("\\u").Append(((int)c).ToString("x4"));
                    else
                        sb.Append(c);
                    break;
            }
        }
        return sb.ToString();
    }
}
