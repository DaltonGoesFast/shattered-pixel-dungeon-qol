// SPD Stream Ecosystem 2.0 — Streamer.bot Action 1: Inbound Event Forwarder
// Wire Contract: docs/WIRE_CONTRACT.md §2.1 (ws://127.0.0.1:5000/ws/streamerbot)
//
// Thin transport pipe ONLY:
// - ZERO economy logic, ZERO cooldowns, ZERO curl.exe, ZERO temp body files, ZERO UDP.
// - Uses Streamer.bot's Custom WebSocket Client (default index 0 -> ws://127.0.0.1:5000/ws/streamerbot)
//   with auto-connect/auto-reconnect enabled in Servers/Clients -> WebSocket Clients.
// - No external NuGet / Newtonsoft dependencies (compiles with default .NET framework refs).

using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.Reflection;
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
        // 7. Donations & Paid Support (YouTube Jewels, Super Sticker, Super Chat, Cheer, Sub, ReSub, GiftSub, GiftBomb, YT Member/Gift)
        else if (trigLower.Contains("jewel") || trigLower == "youtubejewelsgifted" || HasArg("gift.jewelsAmount"))
        {
            msgType = "donation_event";
            payloadJson = BuildYouTubeJewelsPayload();
        }
        else if (trigLower.Contains("super sticker") || trigLower.Contains("supersticker") || trigLower == "youtubesupersticker")
        {
            msgType = "donation_event";
            payloadJson = BuildSuperChatPayload("supersticker");
        }
        else if (trigLower.Contains("super chat") || trigLower.Contains("superchat") || HasArg("microAmount"))
        {
            msgType = "donation_event";
            payloadJson = BuildSuperChatPayload("superchat");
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
        string userColor = FirstArg("color", "userColor");
        string emotesJson = isFirstWords ? "[]" : ExtractEmotesJson();
        string badgesJson = ExtractBadgesJson();

        var sb = new StringBuilder(384);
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
        sb.Append("\"message_id\":\"").Append(JsonEsc(msgId)).Append("\",");
        sb.Append("\"user_color\":\"").Append(JsonEsc(userColor)).Append("\",");
        sb.Append("\"emotes\":").Append(emotesJson).Append(",");
        sb.Append("\"badges\":").Append(badgesJson);
        sb.Append("}");
        return sb.ToString();
    }

    private string ExtractEmotesJson()
    {
        try
        {
            var sb = new StringBuilder(128);
            sb.Append("[");
            int count = 0;

            // 1. Primary: `emotes` enumerable object arg (prefer `args` dict over CPH.TryGetArg).
            object raw;
            if (TryGetRawArg("emotes", out raw) && raw != null && !(raw is string))
            {
                IEnumerable items = raw as IEnumerable;
                if (items != null)
                {
                    foreach (object item in items)
                    {
                        if (item == null)
                            continue;
                        try
                        {
                            string name = GetMemberString(item, "Name", "name");
                            string url = GetMemberString(item, "ImageUrl", "imageUrl", "Url", "url");
                            string id = GetMemberString(item, "Id", "id");
                            int start = GetMemberInt(item, -1, "StartIndex", "startIndex", "Start", "start");
                            int end = GetMemberInt(item, -1, "EndIndex", "endIndex", "End", "end");
                            AppendEmoteJson(sb, ref count, name, url, id, start, end);
                        }
                        catch
                        {
                            // Skip malformed emote entry without breaking chat forwarding.
                        }
                    }
                }
            }

            // 2. Fallback: flattened indexed args (`emotes[i].*` / `emote[i].*`).
            if (count == 0)
            {
                for (int i = 0; i < 64; i++)
                {
                    string name = FirstArg(
                        "emotes[" + i + "].name", "emotes[" + i + "].Name",
                        "emote[" + i + "].name", "emote[" + i + "].Name");
                    string url = FirstArg(
                        "emotes[" + i + "].imageUrl", "emotes[" + i + "].ImageUrl",
                        "emotes[" + i + "].url", "emotes[" + i + "].Url",
                        "emote[" + i + "].imageUrl", "emote[" + i + "].ImageUrl",
                        "emote[" + i + "].url", "emote[" + i + "].Url");
                    string id = FirstArg(
                        "emotes[" + i + "].id", "emotes[" + i + "].Id",
                        "emote[" + i + "].id", "emote[" + i + "].Id");

                    if (string.IsNullOrEmpty(name) && string.IsNullOrEmpty(url) && string.IsNullOrEmpty(id))
                        break;

                    int start = FirstArgInt(-1,
                        "emotes[" + i + "].startIndex", "emotes[" + i + "].StartIndex",
                        "emotes[" + i + "].start", "emotes[" + i + "].Start",
                        "emote[" + i + "].startIndex", "emote[" + i + "].StartIndex",
                        "emote[" + i + "].start", "emote[" + i + "].Start");
                    int end = FirstArgInt(-1,
                        "emotes[" + i + "].endIndex", "emotes[" + i + "].EndIndex",
                        "emotes[" + i + "].end", "emotes[" + i + "].End",
                        "emote[" + i + "].endIndex", "emote[" + i + "].EndIndex",
                        "emote[" + i + "].end", "emote[" + i + "].End");

                    AppendEmoteJson(sb, ref count, name, url, id, start, end);
                }
            }

            // 3. Fallback: `parts` enumerable object arg (entries with type == "emote").
            if (count == 0)
            {
                object partsRaw;
                if (TryGetRawArg("parts", out partsRaw) && partsRaw != null && !(partsRaw is string))
                {
                    IEnumerable parts = partsRaw as IEnumerable;
                    if (parts != null)
                    {
                        foreach (object item in parts)
                        {
                            if (item == null)
                                continue;
                            try
                            {
                                string partType = GetMemberString(item, "Type", "type");
                                if (!string.Equals(partType, "emote", StringComparison.OrdinalIgnoreCase))
                                    continue;

                                string name = GetMemberString(item, "Text", "text", "Name", "name");
                                string url = GetMemberString(item, "ImageUrl", "imageUrl", "Url", "url", "Source", "source");
                                string id = GetMemberString(item, "Id", "id");
                                int start = GetMemberInt(item, -1, "StartIndex", "startIndex", "Start", "start");
                                int end = GetMemberInt(item, -1, "EndIndex", "endIndex", "End", "end");
                                AppendEmoteJson(sb, ref count, name, url, id, start, end);
                            }
                            catch
                            {
                                // Skip malformed part entry.
                            }
                        }
                    }
                }
            }

            // 4. Fallback: flattened `parts[i].*` args (entries with type == "emote").
            if (count == 0)
            {
                for (int i = 0; i < 64; i++)
                {
                    string partType = FirstArg("parts[" + i + "].type", "parts[" + i + "].Type");
                    string name = FirstArg(
                        "parts[" + i + "].text", "parts[" + i + "].Text",
                        "parts[" + i + "].name", "parts[" + i + "].Name");
                    string url = FirstArg(
                        "parts[" + i + "].imageUrl", "parts[" + i + "].ImageUrl",
                        "parts[" + i + "].url", "parts[" + i + "].Url",
                        "parts[" + i + "].source", "parts[" + i + "].Source");
                    string id = FirstArg("parts[" + i + "].id", "parts[" + i + "].Id");

                    if (string.IsNullOrEmpty(partType) && string.IsNullOrEmpty(name)
                        && string.IsNullOrEmpty(url) && string.IsNullOrEmpty(id))
                        break;

                    if (!string.Equals(partType, "emote", StringComparison.OrdinalIgnoreCase))
                        continue;

                    int start = FirstArgInt(-1,
                        "parts[" + i + "].startIndex", "parts[" + i + "].StartIndex",
                        "parts[" + i + "].start", "parts[" + i + "].Start");
                    int end = FirstArgInt(-1,
                        "parts[" + i + "].endIndex", "parts[" + i + "].EndIndex",
                        "parts[" + i + "].end", "parts[" + i + "].End");

                    AppendEmoteJson(sb, ref count, name, url, id, start, end);
                }
            }

            sb.Append("]");
            return sb.ToString();
        }
        catch
        {
            return "[]";
        }
    }

    private static void AppendEmoteJson(
        StringBuilder sb, ref int count, string name, string url, string id, int start, int end)
    {
        string normUrl = NormalizeMediaUrl(url);
        if (string.IsNullOrEmpty(normUrl) && !string.IsNullOrEmpty(id))
            normUrl = "https://static-cdn.jtvnw.net/emoticons/v2/" + id.Trim() + "/default/dark/2.0";

        if (string.IsNullOrEmpty(name) && string.IsNullOrEmpty(normUrl))
            return;

        if (count > 0) sb.Append(",");
        sb.Append("{\"name\":\"").Append(JsonEsc(name))
          .Append("\",\"url\":\"").Append(JsonEsc(normUrl))
          .Append("\",\"start\":").Append(start)
          .Append(",\"end\":").Append(end)
          .Append("}");
        count++;
    }

    private string ExtractBadgesJson()
    {
        try
        {
            var sb = new StringBuilder(128);
            sb.Append("[");
            int count = 0;

            object raw;
            if (TryGetRawArg("badges", out raw) && raw != null && !(raw is string))
            {
                IEnumerable items = raw as IEnumerable;
                if (items != null)
                {
                    foreach (object item in items)
                    {
                        if (item == null)
                            continue;
                        try
                        {
                            string name = GetMemberString(item, "Name", "name");
                            string url = NormalizeMediaUrl(GetMemberString(item, "ImageUrl", "imageUrl", "Url", "url"));

                            if (string.IsNullOrEmpty(name) && string.IsNullOrEmpty(url))
                                continue;

                            if (count > 0) sb.Append(",");
                            sb.Append("{\"name\":\"").Append(JsonEsc(name))
                              .Append("\",\"url\":\"").Append(JsonEsc(url))
                              .Append("\"}");
                            count++;
                        }
                        catch
                        {
                            // Skip malformed badge entry without breaking chat forwarding.
                        }
                    }
                }
            }

            if (count == 0)
            {
                for (int i = 0; i < 64; i++)
                {
                    string name = FirstArg("badges[" + i + "].name", "badges[" + i + "].Name");
                    string url = NormalizeMediaUrl(FirstArg(
                        "badges[" + i + "].imageUrl", "badges[" + i + "].ImageUrl",
                        "badges[" + i + "].url", "badges[" + i + "].Url"));

                    if (string.IsNullOrEmpty(name) && string.IsNullOrEmpty(url))
                        break;

                    if (count > 0) sb.Append(",");
                    sb.Append("{\"name\":\"").Append(JsonEsc(name))
                      .Append("\",\"url\":\"").Append(JsonEsc(url))
                      .Append("\"}");
                    count++;
                }
            }

            sb.Append("]");
            return sb.ToString();
        }
        catch
        {
            return "[]";
        }
    }

    private static string NormalizeMediaUrl(string url)
    {
        if (string.IsNullOrWhiteSpace(url))
            return "";
        string u = url.Trim();
        if (u.StartsWith("//", StringComparison.Ordinal))
            u = "https:" + u;
        else if (u.StartsWith("http://", StringComparison.OrdinalIgnoreCase))
            u = "https://" + u.Substring(7);
        return u;
    }

    private static object GetMemberValue(object target, string memberName)
    {
        if (target == null || string.IsNullOrEmpty(memberName))
            return null;

        try
        {
            IDictionary dict = target as IDictionary;
            if (dict != null)
            {
                if (dict.Contains(memberName))
                    return dict[memberName];
                foreach (object key in dict.Keys)
                {
                    if (key != null && string.Equals(key.ToString(), memberName, StringComparison.OrdinalIgnoreCase))
                        return dict[key];
                }
                return null;
            }

            Type t = target.GetType();
            const BindingFlags exactFlags = BindingFlags.Public | BindingFlags.Instance;
            const BindingFlags anyCaseFlags = exactFlags | BindingFlags.IgnoreCase;

            PropertyInfo prop = t.GetProperty(memberName, exactFlags) ?? t.GetProperty(memberName, anyCaseFlags);
            if (prop != null && prop.CanRead && prop.GetIndexParameters().Length == 0)
                return prop.GetValue(target, null);

            FieldInfo field = t.GetField(memberName, exactFlags) ?? t.GetField(memberName, anyCaseFlags);
            if (field != null)
                return field.GetValue(target);
        }
        catch
        {
            return null;
        }

        return null;
    }

    private static string GetMemberString(object target, params string[] names)
    {
        if (target == null || names == null)
            return "";

        foreach (string n in names)
        {
            object val = GetMemberValue(target, n);
            if (val != null)
            {
                string s = val.ToString();
                if (!string.IsNullOrWhiteSpace(s))
                    return s.Trim();
            }
        }
        return "";
    }

    private static int GetMemberInt(object target, int fallback, params string[] names)
    {
        if (target == null || names == null)
            return fallback;

        foreach (string n in names)
        {
            object val = GetMemberValue(target, n);
            if (val == null)
                continue;
            try
            {
                if (val is int)
                    return (int)val;
                if (val is long)
                    return (int)(long)val;
                int parsed;
                if (int.TryParse(val.ToString().Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out parsed))
                    return parsed;
            }
            catch
            {
                // Ignore unconvertible member value.
            }
        }
        return fallback;
    }

    private string BuildYouTubeJewelsPayload()
    {
        string user = FirstArg("userName", "user", "displayName");
        string giftName = FirstArg("gift.name", "giftName", "gift.altText");
        long jewels = ArgLong("gift.jewelsAmount", ArgLong("jewelsAmount", ArgLong("jewels", 0)));
        int count = ArgInt("gift.comboCount", ArgInt("comboCount", ArgInt("count", 1)));
        if (count < 1) count = 1;
        // YouTube creator payout rate: 2 Jewels = 1 Ruby = $0.01 USD (0.5 cents per Jewel).
        int amountCents = jewels > 0 ? (int)Math.Round(jewels * 0.5, MidpointRounding.AwayFromZero) : 0;
        string message = jewels > 0 ? (jewels + " Jewels") : "";
        string eventId = ResolveEventId("youtube", "youtube_jewels");

        return BuildDonationJson("youtube", "youtube_jewels", user, amountCents, count, "", 0, 0, message, eventId, giftName);
    }

    private string BuildSuperChatPayload(string kind)
    {
        string user = FirstArg("userName", "user", "displayName");
        string message = FirstArg("message", "comment", "rawMessage", "msg");
        long micro = ArgLong("microAmount", 0);
        int amountCents = micro > 0
            ? (int)Math.Round(micro / 10000.0, MidpointRounding.AwayFromZero)
            : ParseCurrencyToCents(FirstArg("amount", "amountFormatted"));
        string eventId = ResolveEventId("youtube", kind);

        return BuildDonationJson("youtube", kind, user, amountCents, 1, "", 0, 0, message, eventId);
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
        int count, string tier, int months, int bits, string message, string eventId,
        string giftName = "")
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
        sb.Append("\"gift_name\":\"").Append(JsonEsc(giftName)).Append("\",");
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

    private bool TryGetRawArg(string name, out object raw)
    {
        raw = null;
        if (args != null && args.TryGetValue(name, out raw) && raw != null)
            return true;
        raw = null;
        if (CPH.TryGetArg(name, out raw) && raw != null)
            return true;
        raw = null;
        return false;
    }

    private int FirstArgInt(int fallback, params string[] names)
    {
        foreach (string n in names)
        {
            object raw;
            if (TryGetRawArg(n, out raw) && raw != null)
            {
                if (raw is int)
                    return (int)raw;
                if (raw is long)
                    return (int)(long)raw;
                int parsed;
                if (int.TryParse(raw.ToString().Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out parsed))
                    return parsed;
            }
        }
        return fallback;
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
