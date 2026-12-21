// SPD Stream Ecosystem 2.0 — Streamer.bot Action 2: Outbound Hub Command Executor
// Wire Contract: docs/WIRE_CONTRACT.md §2.2 (ws://127.0.0.1:5000/ws/streamerbot)
//
// Trigger: Core -> WebSocket -> Custom Client -> Message (on "SPD Stream Hub" client).
// Handles Hub -> Streamer.bot messages:
//   - "chat_reply"  -> Twitch chat, YouTube chat, or both
//   - "tts_speak"   -> Native Speaker.bot -> Speak (CPH.TtsSpeak)
//   - "poll_create" -> Native Twitch poll (CPH.TwitchPollCreate) + YouTube poll sub-action trigger args
//   - "poll_end"    -> Native Twitch poll terminate + YouTube End Poll sub-action trigger arg
//   - "ping"        -> Replies "pong" over the WebSocket client
//   - "error"       -> Logs Hub warning
//
// ZERO economy logic, ZERO curl.exe, ZERO temp files, ZERO external NuGet dependencies.

using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

public class CPHInline
{
    private const int DEFAULT_WS_CLIENT_INDEX = 0;
    private const string DEFAULT_TTS_ALIAS = "Default";
    private const int YOUTUBE_MAX_CHAT_LEN = 200;
    private const int TWITCH_POLL_TITLE_MAX = 60;
    private const int TWITCH_POLL_CHOICE_MAX = 25;
    private const int YOUTUBE_POLL_TITLE_MAX = 100;
    private const int YOUTUBE_POLL_OPTION_MAX = 35;

    public bool Execute()
    {
        // Always clear YouTube poll sub-action gate so non-poll frames skip YouTube poll sub-actions.
        CPH.SetArgument("hubYtPollAction", "");

        string raw = "";
        if (!CPH.TryGetArg("message", out raw) || string.IsNullOrWhiteSpace(raw))
        {
            if (!CPH.TryGetArg("data", out raw) || string.IsNullOrWhiteSpace(raw))
                return true;
        }

        string msgType = ExtractJsonString(raw, "type");
        if (string.IsNullOrWhiteSpace(msgType))
        {
            CPH.LogWarn("SPD2 HubOutboundExecutor: received frame without 'type': " + Truncate(raw, 120));
            return false;
        }

        string payload = ExtractJsonObject(raw, "payload") ?? "{}";

        switch (msgType.Trim().ToLowerInvariant())
        {
            case "chat_reply":
                HandleChatReply(payload);
                return true;

            case "tts_speak":
                HandleTtsSpeak(payload);
                return true;

            case "poll_create":
                HandlePollCreate(payload);
                return true;

            case "poll_end":
                HandlePollEnd(payload);
                return true;

            case "ping":
                HandlePing(payload);
                return true;

            case "pong":
                return true;

            case "error":
                string code = ExtractJsonString(payload, "code");
                string errMsg = ExtractJsonString(payload, "message");
                CPH.LogWarn("SPD2 Hub error [" + code + "]: " + errMsg);
                return true;

            default:
                CPH.LogDebug("SPD2 HubOutboundExecutor: ignoring unknown Hub message type '" + msgType + "'");
                return true;
        }
    }

    private void HandleChatReply(string payload)
    {
        string text = ExtractJsonString(payload, "text");
        if (string.IsNullOrWhiteSpace(text))
            return;

        string platform = (ExtractJsonString(payload, "platform") ?? "twitch").Trim().ToLowerInvariant();
        string replyToId = ExtractJsonString(payload, "reply_to_id");

        if (platform == "twitch" || platform == "both")
        {
            if (!string.IsNullOrWhiteSpace(replyToId))
                CPH.TwitchReplyToMessage(text, replyToId, true, true);
            else
                CPH.SendMessage(text, true, true);
        }

        if (platform == "youtube" || platform == "both")
        {
            string ytText = Truncate(text, YOUTUBE_MAX_CHAT_LEN);
            CPH.SendYouTubeMessage(ytText, true, true, null);
        }
    }

    private void HandleTtsSpeak(string payload)
    {
        string text = ExtractJsonString(payload, "text");
        if (string.IsNullOrWhiteSpace(text))
            return;

        string voiceAlias = ExtractJsonString(payload, "voice_alias");
        if (string.IsNullOrWhiteSpace(voiceAlias))
            voiceAlias = DEFAULT_TTS_ALIAS;

        string priority = ExtractJsonString(payload, "priority");
        if (string.IsNullOrWhiteSpace(priority))
            priority = "normal";

        // Expose args as well in case an operator adds an optional visual sub-action.
        CPH.SetArgument("hubTtsText", text);
        CPH.SetArgument("hubTtsVoice", voiceAlias);
        CPH.SetArgument("hubTtsPriority", priority);

        // Native Speaker.bot -> Speak integration
        CPH.TtsSpeak(voiceAlias, text, false);
    }

    private void HandlePollCreate(string payload)
    {
        string pollId = ExtractJsonString(payload, "poll_id") ?? "";
        string title = ExtractJsonString(payload, "title");
        if (string.IsNullOrWhiteSpace(title))
            title = "Name the hero";
        title = title.Trim();

        int durationSec = (int)ExtractJsonLong(payload, "duration_sec", 60);
        if (durationSec < 15) durationSec = 15;
        if (durationSec > 1800) durationSec = 1800;

        int cpPerVote = (int)ExtractJsonLong(payload, "channel_points_per_vote", 0);
        if (cpPerVote < 0) cpPerVote = 0;

        List<string> options = ExtractJsonStringArray(payload, "options");
        List<string> platforms = ExtractJsonStringArray(payload, "platforms");
        if (platforms.Count == 0)
        {
            platforms.Add("twitch");
            platforms.Add("youtube");
        }

        bool wantTwitch = ContainsIgnoreCase(platforms, "twitch");
        bool wantYouTube = ContainsIgnoreCase(platforms, "youtube");

        if (options.Count < 2)
        {
            CPH.LogWarn("SPD2 HubOutboundExecutor: poll_create requires at least 2 options.");
            if (wantTwitch)
                SendPollStatus(pollId, "twitch", "failed", "", title, "Need at least 2 poll options");
            if (wantYouTube)
                SendPollStatus(pollId, "youtube", "failed", "", title, "Need at least 2 poll options");
            return;
        }

        if (wantTwitch)
        {
            try
            {
                string twTitle = Truncate(title, TWITCH_POLL_TITLE_MAX);
                var twChoices = new List<string>();
                for (int i = 0; i < options.Count && i < 5; i++)
                {
                    string opt = (options[i] ?? "").Trim();
                    if (!string.IsNullOrWhiteSpace(opt))
                        twChoices.Add(Truncate(opt, TWITCH_POLL_CHOICE_MAX));
                }
                bool created = CPH.TwitchPollCreate(twTitle, twChoices, durationSec, cpPerVote);
                if (created)
                {
                    SendPollStatus(pollId, "twitch", "created", "", twTitle, "");
                }
                else
                {
                    CPH.LogWarn("SPD2 HubOutboundExecutor: TwitchPollCreate returned false (offline or unavailable).");
                    SendPollStatus(pollId, "twitch", "failed", "", twTitle, "TwitchPollCreate returned false");
                }
            }
            catch (Exception ex)
            {
                CPH.LogWarn("SPD2 HubOutboundExecutor: TwitchPollCreate failed: " + ex.Message);
                SendPollStatus(pollId, "twitch", "failed", "", title, ex.Message);
            }
        }

        if (wantYouTube)
        {
            if (!HasActiveYouTubeBroadcast())
            {
                CPH.LogInfo("SPD2 HubOutboundExecutor: skipping YouTube poll (no active monitored broadcast).");
                SendPollStatus(pollId, "youtube", "unavailable", "", title, "No active monitored YouTube broadcast");
            }
            else
            {
                string ytTitle = Truncate(title, YOUTUBE_POLL_TITLE_MAX);
                var ytOpts = new List<string>();
                for (int i = 0; i < options.Count && i < 4; i++)
                {
                    string opt = (options[i] ?? "").Trim();
                    if (!string.IsNullOrWhiteSpace(opt))
                        ytOpts.Add(Truncate(opt, YOUTUBE_POLL_OPTION_MAX));
                }

                // Populate args for the conditional YouTube -> Polls -> Create Poll sub-action (type 4011).
                CPH.SetArgument("hubPollId", pollId);
                CPH.SetArgument("hubPollTitle", ytTitle);
                CPH.SetArgument("hubPollOpt1", ytOpts.Count > 0 ? ytOpts[0] : "");
                CPH.SetArgument("hubPollOpt2", ytOpts.Count > 1 ? ytOpts[1] : "");
                CPH.SetArgument("hubPollOpt3", ytOpts.Count > 2 ? ytOpts[2] : "");
                CPH.SetArgument("hubPollOpt4", ytOpts.Count > 3 ? ytOpts[3] : "");
                CPH.SetArgument("hubYtPollAction", "create");
                CPH.LogInfo("SPD2 HubOutboundExecutor: armed YouTube poll create (pollId=" + pollId + ", title=\"" + ytTitle + "\", options=" + ytOpts.Count + ").");

                SendPollStatus(pollId, "youtube", "created", "", ytTitle, "");
            }
        }
    }

    private void HandlePollEnd(string payload)
    {
        string pollId = ExtractJsonString(payload, "poll_id") ?? "";
        string twitchPollId = ExtractJsonString(payload, "twitch_poll_id") ?? "";
        List<string> platforms = ExtractJsonStringArray(payload, "platforms");
        if (platforms.Count == 0)
            platforms.Add("youtube");

        if (ContainsIgnoreCase(platforms, "twitch") && !string.IsNullOrWhiteSpace(twitchPollId))
        {
            try
            {
                CPH.TwitchPollTerminate(twitchPollId);
                SendPollStatus(pollId, "twitch", "ended", twitchPollId, "", "");
            }
            catch (Exception ex)
            {
                CPH.LogWarn("SPD2 HubOutboundExecutor: TwitchPollTerminate failed: " + ex.Message);
            }
        }

        if (ContainsIgnoreCase(platforms, "youtube"))
        {
            if (HasActiveYouTubeBroadcast())
            {
                // Gate for the conditional YouTube -> Polls -> End Poll sub-action (type 4012).
                CPH.SetArgument("hubYtPollAction", "end");
                CPH.LogInfo("SPD2 HubOutboundExecutor: armed YouTube poll end (pollId=" + pollId + ").");
                SendPollStatus(pollId, "youtube", "ended", "", "", "");
            }
            else
            {
                SendPollStatus(pollId, "youtube", "unavailable", "", "", "No active monitored YouTube broadcast");
            }
        }
    }

    private bool HasActiveYouTubeBroadcast()
    {
        try
        {
            var broadcasts = CPH.YouTubeGetMonitoredBroadcasts();
            if (broadcasts != null && broadcasts.Count > 0)
                return true;
            var latest = CPH.YouTubeGetLatestMonitoredBroadcast();
            return latest != null;
        }
        catch (Exception ex)
        {
            CPH.LogDebug("SPD2 HubOutboundExecutor: YouTube broadcast probe threw: " + ex.Message);
            return false;
        }
    }

    private void SendPollStatus(
        string pollId, string platform, string status, string platformPollId, string title, string error)
    {
        int clientIndex = ResolveWsClientIndex();
        long now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        var sb = new StringBuilder(256);
        sb.Append("{\"v\":2,\"type\":\"poll_status\",\"ts\":").Append(now).Append(",\"payload\":{");
        sb.Append("\"poll_id\":\"").Append(JsonEsc(pollId)).Append("\",");
        sb.Append("\"platform\":\"").Append(JsonEsc(platform)).Append("\",");
        sb.Append("\"status\":\"").Append(JsonEsc(status)).Append("\",");
        sb.Append("\"platform_poll_id\":\"").Append(JsonEsc(platformPollId)).Append("\",");
        sb.Append("\"title\":\"").Append(JsonEsc(title)).Append("\",");
        sb.Append("\"error\":\"").Append(JsonEsc(error)).Append("\"");
        sb.Append("}}");
        if (CPH.WebsocketIsConnected(clientIndex))
            CPH.WebsocketSend(sb.ToString(), clientIndex);
    }

    private void HandlePing(string payload)
    {
        int clientIndex = ResolveWsClientIndex();
        long now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        long clientTs = ExtractJsonLong(payload, "client_ts", now);
        string pong = "{\"v\":2,\"type\":\"pong\",\"ts\":" + now + ",\"payload\":{\"client_ts\":" + clientTs + "}}";
        if (CPH.WebsocketIsConnected(clientIndex))
            CPH.WebsocketSend(pong, clientIndex);
    }

    private int ResolveWsClientIndex()
    {
        int clientIndex = DEFAULT_WS_CLIENT_INDEX;
        string idxRaw;
        if (CPH.TryGetArg("hubWsClientIndex", out idxRaw) && !string.IsNullOrWhiteSpace(idxRaw))
            int.TryParse(idxRaw.Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out clientIndex);
        return clientIndex;
    }

    private static bool ContainsIgnoreCase(List<string> list, string target)
    {
        if (list == null || string.IsNullOrEmpty(target))
            return false;
        for (int i = 0; i < list.Count; i++)
        {
            if (string.Equals(list[i], target, StringComparison.OrdinalIgnoreCase))
                return true;
        }
        return false;
    }

    private static string Truncate(string s, int maxLen)
    {
        if (string.IsNullOrEmpty(s) || s.Length <= maxLen)
            return s ?? "";
        if (maxLen <= 3)
            return s.Substring(0, maxLen);
        return s.Substring(0, maxLen - 3) + "...";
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

    // --- Minimal zero-dependency JSON field extractors ---

    private static int FindPropertyValueStart(string json, string key)
    {
        if (string.IsNullOrEmpty(json) || string.IsNullOrEmpty(key))
            return -1;

        string needle = "\"" + key + "\"";
        int idx = 0;
        while (idx < json.Length)
        {
            int pos = json.IndexOf(needle, idx, StringComparison.Ordinal);
            if (pos < 0)
                return -1;

            // Ensure not inside an escaped quote
            if (pos > 0 && json[pos - 1] == '\\')
            {
                idx = pos + needle.Length;
                continue;
            }

            int colon = pos + needle.Length;
            while (colon < json.Length && char.IsWhiteSpace(json[colon]))
                colon++;
            if (colon >= json.Length || json[colon] != ':')
            {
                idx = pos + needle.Length;
                continue;
            }

            int valStart = colon + 1;
            while (valStart < json.Length && char.IsWhiteSpace(json[valStart]))
                valStart++;
            return valStart < json.Length ? valStart : -1;
        }
        return -1;
    }

    private static string ReadJsonStringAt(string json, int start, out int nextPos)
    {
        nextPos = start;
        if (start < 0 || start >= json.Length || json[start] != '"')
            return null;

        var sb = new StringBuilder();
        int i = start + 1;
        while (i < json.Length)
        {
            char c = json[i];
            if (c == '\\' && i + 1 < json.Length)
            {
                char next = json[i + 1];
                switch (next)
                {
                    case '"':  sb.Append('"');  i += 2; continue;
                    case '\\': sb.Append('\\'); i += 2; continue;
                    case '/':  sb.Append('/');  i += 2; continue;
                    case 'b':  sb.Append('\b'); i += 2; continue;
                    case 'f':  sb.Append('\f'); i += 2; continue;
                    case 'n':  sb.Append('\n'); i += 2; continue;
                    case 'r':  sb.Append('\r'); i += 2; continue;
                    case 't':  sb.Append('\t'); i += 2; continue;
                    case 'u':
                        if (i + 5 < json.Length)
                        {
                            string hex = json.Substring(i + 2, 4);
                            int codePoint;
                            if (int.TryParse(hex, NumberStyles.HexNumber, CultureInfo.InvariantCulture, out codePoint))
                            {
                                sb.Append((char)codePoint);
                                i += 6;
                                continue;
                            }
                        }
                        break;
                }
            }
            if (c == '"')
            {
                nextPos = i + 1;
                return sb.ToString();
            }
            sb.Append(c);
            i++;
        }
        nextPos = i;
        return sb.ToString();
    }

    private static string ExtractJsonString(string json, string key)
    {
        int start = FindPropertyValueStart(json, key);
        int nextPos;
        return ReadJsonStringAt(json, start, out nextPos);
    }

    private static List<string> ExtractJsonStringArray(string json, string key)
    {
        var result = new List<string>();
        int start = FindPropertyValueStart(json, key);
        if (start < 0 || start >= json.Length || json[start] != '[')
            return result;

        int i = start + 1;
        while (i < json.Length)
        {
            while (i < json.Length && (char.IsWhiteSpace(json[i]) || json[i] == ','))
                i++;
            if (i >= json.Length || json[i] == ']')
                break;
            if (json[i] == '"')
            {
                int nextPos;
                string item = ReadJsonStringAt(json, i, out nextPos);
                if (item != null)
                    result.Add(item);
                i = nextPos;
            }
            else
            {
                while (i < json.Length && json[i] != ',' && json[i] != ']')
                    i++;
            }
        }
        return result;
    }

    private static long ExtractJsonLong(string json, string key, long fallback)
    {
        int start = FindPropertyValueStart(json, key);
        if (start < 0)
            return fallback;
        int end = start;
        if (end < json.Length && json[end] == '-')
            end++;
        while (end < json.Length && char.IsDigit(json[end]))
            end++;
        if (end <= start)
            return fallback;
        long val;
        return long.TryParse(json.Substring(start, end - start), NumberStyles.Integer, CultureInfo.InvariantCulture, out val)
            ? val
            : fallback;
    }

    private static string ExtractJsonObject(string json, string key)
    {
        int start = FindPropertyValueStart(json, key);
        if (start < 0 || json[start] != '{')
            return null;

        int depth = 0;
        bool inString = false;
        for (int i = start; i < json.Length; i++)
        {
            char c = json[i];
            if (c == '"' && (i == 0 || json[i - 1] != '\\'))
            {
                inString = !inString;
                continue;
            }
            if (inString)
                continue;
            if (c == '{')
                depth++;
            else if (c == '}')
            {
                depth--;
                if (depth == 0)
                    return json.Substring(start, i - start + 1);
            }
        }
        return null;
    }
}
