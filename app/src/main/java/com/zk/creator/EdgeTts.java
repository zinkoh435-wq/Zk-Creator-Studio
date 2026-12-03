package com.zk.creator;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

// Free Microsoft Edge "Read Aloud" TTS client (no API key). Implements the
// public edge-tts WebSocket protocol: Sec-MS-GEC is the uppercase SHA-256 hex
// of "<windows-file-time-ticks><trusted-client-token>", where the ticks are
// the current Unix time rounded down to a 5-minute boundary and converted to
// 100-ns intervals since 1601-01-01. All methods are blocking; call off the
// main thread.
final class EdgeTts {
 static final String VOICE_MALE = "my-MM-ThihaNeural";   // Thiha
 static final String VOICE_FEMALE = "my-MM-NilarNeural"; // Nilar
 private static final String TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
 private static final String GEC_VERSION = "1-130.0.2849.68";
 private static final String WSS = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1";
 private static final int CHUNK_CHARS = 300;
 private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
  .connectTimeout(20, TimeUnit.SECONDS)
  .readTimeout(0, TimeUnit.MILLISECONDS)
  .build();

 private EdgeTts() {}

 static String secMsGec() throws Exception {
  long sec = System.currentTimeMillis() / 1000L;
  sec -= sec % 300L;
  long ticks = (sec + 11644473600L) * 10000000L;
  byte[] digest = MessageDigest.getInstance("SHA-256")
   .digest((ticks + TOKEN).getBytes(StandardCharsets.US_ASCII));
  StringBuilder sb = new StringBuilder(64);
  for (byte b : digest) sb.append(String.format("%02X", b & 0xff));
  return sb.toString();
 }

 private static String dateString() {
  SimpleDateFormat f = new SimpleDateFormat(
   "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US);
  f.setTimeZone(TimeZone.getTimeZone("UTC"));
  return f.format(new java.util.Date());
 }

 private static String pct(int v) { return (v >= 0 ? "+" : "") + v + "%"; }

 private static String escapeXml(String s) {
  return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
   .replace("\"", "&quot;").replace("'", "&apos;");
 }

 // Splits text into sentence-ish chunks of at most CHUNK_CHARS characters so
 // long scripts are synthesized sequentially and concatenated.
 static List<String> split(String text) {
  List<String> sentences = new ArrayList<>();
  StringBuilder cur = new StringBuilder();
  for (int i = 0; i < text.length(); i++) {
   char ch = text.charAt(i);
   cur.append(ch);
   if (ch == '။' || ch == '?' || ch == '!' || ch == '…' || ch == '\n' || ch == '.') {
    sentences.add(cur.toString());
    cur.setLength(0);
   }
  }
  if (cur.length() > 0) sentences.add(cur.toString());
  List<String> chunks = new ArrayList<>();
  StringBuilder pack = new StringBuilder();
  for (String raw : sentences) {
   String s = raw.trim();
   if (s.isEmpty()) continue;
   while (s.length() > CHUNK_CHARS) {
    if (pack.length() > 0) { chunks.add(pack.toString()); pack.setLength(0); }
    chunks.add(s.substring(0, CHUNK_CHARS));
    s = s.substring(CHUNK_CHARS).trim();
   }
   if (s.isEmpty()) continue;
   if (pack.length() + s.length() + 1 > CHUNK_CHARS) {
    chunks.add(pack.toString());
    pack.setLength(0);
   }
   if (pack.length() > 0) pack.append(' ');
   pack.append(s);
  }
  if (pack.length() > 0) chunks.add(pack.toString());
  return chunks;
 }

 // Synthesizes the whole text and returns one MP3 file (cache dir).
 static File synthesize(Context ctx, String text, String voice, int ratePct, int pitchPct) throws Exception {
  List<String> chunks = split(text);
  if (chunks.isEmpty()) throw new Exception("Edge TTS: empty text");
  ByteArrayOutputStream all = new ByteArrayOutputStream();
  for (String chunk : chunks) synthChunk(chunk, voice, ratePct, pitchPct, all);
  if (all.size() == 0) throw new Exception("Edge TTS: no audio received");
  File f = new File(ctx.getCacheDir(), "edge_tts.mp3");
  try (FileOutputStream o = new FileOutputStream(f)) { o.write(all.toByteArray()); }
  return f;
 }

 private static void synthChunk(String text, String voice, int ratePct, int pitchPct,
                                final ByteArrayOutputStream out) throws Exception {
  String connId = UUID.randomUUID().toString().replace("-", "");
  String url = WSS + "?TrustedClientToken=" + TOKEN
   + "&ConnectionId=" + connId
   + "&Sec-MS-GEC=" + secMsGec()
   + "&Sec-MS-GEC-Version=" + GEC_VERSION;
  String muid = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.US);
  Request req = new Request.Builder().url(url)
   .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0")
   .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
   .header("Accept-Language", "en-US,en;q=0.9")
   .header("Cookie", "muid=" + muid + ";")
   .build();
  final CountDownLatch done = new CountDownLatch(1);
  final Exception[] error = new Exception[1];
  final int[] chunkBytes = new int[1];
  final String config = "X-Timestamp: " + dateString() + "\r\n"
   + "Content-Type: application/json; charset=utf-8\r\n"
   + "Path: speech.config\r\n\r\n"
   + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":"
   + "{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},"
   + "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}";
  String ssml = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\""
   + " xmlns:mstts=\"https://www.w3.org/2001/mstts\" xml:lang=\"my-MM\">"
   + "<voice name=\"" + voice + "\">"
   + "<prosody pitch=\"" + pct(pitchPct) + "\" rate=\"" + pct(ratePct) + "\" volume=\"+0%\">"
   + escapeXml(text)
   + "</prosody></voice></speak>";
  final String ssmlMsg = "X-RequestId: " + connId + "\r\n"
   + "Content-Type: application/ssml+xml\r\n"
   + "X-Timestamp: " + dateString() + "\r\n"
   + "Path: ssml\r\n\r\n" + ssml;
  WebSocket ws = CLIENT.newWebSocket(req, new WebSocketListener() {
   @Override public void onOpen(WebSocket socket, Response response) {
    socket.send(config);
    socket.send(ssmlMsg);
   }
   @Override public void onMessage(WebSocket socket, String text) {
    if (text.contains("Path:turn.end")) {
     socket.close(1000, null);
     done.countDown();
    }
   }
   @Override public void onMessage(WebSocket socket, ByteString bytes) {
    try {
     byte[] raw = bytes.toByteArray();
     if (raw.length < 2) return;
     int hlen = ((raw[0] & 0xff) << 8) | (raw[1] & 0xff);
     if (raw.length < 2 + hlen) return;
     String header = new String(raw, 2, hlen, StandardCharsets.US_ASCII);
     if (header.contains("Path:audio") && !header.contains("audio.metadata")) {
      int n = raw.length - 2 - hlen;
      synchronized (out) { out.write(raw, 2 + hlen, n); }
      chunkBytes[0] += n;
     }
    } catch (Exception ignored) {}
   }
   @Override public void onFailure(WebSocket socket, Throwable t, Response response) {
    error[0] = t instanceof Exception ? (Exception) t : new Exception(t);
    done.countDown();
   }
   @Override public void onClosed(WebSocket socket, int code, String reason) {
    done.countDown();
   }
  });
  try {
   if (!done.await(90, TimeUnit.SECONDS)) {
    ws.cancel();
    throw new Exception("Edge TTS timeout");
   }
  } catch (InterruptedException e) {
   ws.cancel();
   Thread.currentThread().interrupt();
   throw new Exception("Edge TTS interrupted");
  }
  if (error[0] != null) throw error[0];
  if (chunkBytes[0] == 0) throw new Exception("Edge TTS: no audio in response");
 }
}
