package com.xingyue.gamebox;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CustomerServicePage {

    private static final String BASE = "https://6.wc3.tech";
    private static final int REQUEST_PICK_IMAGE = 7142;
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final int BG = Color.rgb(20, 15, 39);
    private static final int PURPLE = Color.rgb(126, 87, 194);
    private static final int TEXT = Color.rgb(240, 235, 255);
    private static final int MUTED = Color.rgb(170, 160, 195);

    private static CustomerServicePage activeInstance;

    private final Activity activity;
    private final UserAuth auth;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Bitmap> imageCache = new ConcurrentHashMap<>();

    private Dialog dialog;
    private LinearLayout messageList;
    private ScrollView scrollView;
    private EditText input;
    private TextView statusText;
    private TextView sendButton;
    private TextView imageButton;

    private String conversationId = "";
    private boolean busy = false;
    private boolean closed = false;
    private String lastMessageId = "";

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (closed || dialog == null || !dialog.isShowing()) {
                return;
            }
            loadMessages(false);
            handler.postDelayed(this, 5000);
        }
    };

    private static class MessageItem {
        String role;
        String content;
        String imageKey;
        Bitmap thumbnail;
    }

    private CustomerServicePage(Activity activity, UserAuth auth) {
        this.activity = activity;
        this.auth = auth;
    }

    public static void open(Activity activity, UserAuth auth) {
        if (activity == null || auth == null || activity.isFinishing()) {
            return;
        }
        CustomerServicePage page = new CustomerServicePage(activity, auth);
        activeInstance = page;
        page.show();
    }

    public static void onImagePicked(Activity activity, Uri uri) {
        CustomerServicePage page = activeInstance;
        if (page == null || page.activity != activity || page.closed || uri == null) {
            return;
        }
        page.prepareImage(uri);
    }

    private void show() {
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(12));
        root.setBackground(round(BG, 20));

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        TextView title = text("联系客服", 20, TEXT, true);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(42), 1));

        TextView close = text("✕", 22, MUTED, true);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        root.addView(header);

        statusText = text("正在连接客服…", 12, MUTED, false);
        statusText.setPadding(0, 0, 0, dp(8));
        root.addView(statusText);

        scrollView = new ScrollView(activity);
        scrollView.setFillViewport(true);
        scrollView.setBackground(round(Color.rgb(27, 21, 49), 14));

        messageList = new LinearLayout(activity);
        messageList.setOrientation(LinearLayout.VERTICAL);
        messageList.setPadding(dp(10), dp(12), dp(10), dp(12));
        scrollView.addView(messageList);

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        scrollParams.topMargin = dp(4);
        scrollParams.bottomMargin = dp(10);
        root.addView(scrollView, scrollParams);

        LinearLayout bottom = new LinearLayout(activity);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);

        input = new EditText(activity);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setHint("输入消息…");
        input.setTextSize(14);
        input.setMaxLines(4);
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        input.setBackground(round(Color.rgb(39, 31, 66), 16));
        bottom.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1));

        imageButton = text("图片", 13, TEXT, true);
        imageButton.setGravity(Gravity.CENTER);
        imageButton.setBackground(round(Color.rgb(65, 53, 91), 14));
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(54), dp(48));
        imageParams.leftMargin = dp(6);
        bottom.addView(imageButton, imageParams);
        imageButton.setOnClickListener(v -> chooseImage());

        sendButton = text("发送", 14, Color.WHITE, true);
        sendButton.setGravity(Gravity.CENTER);
        sendButton.setBackground(round(PURPLE, 14));
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(60), dp(48));
        sendParams.leftMargin = dp(6);
        bottom.addView(sendButton, sendParams);
        sendButton.setOnClickListener(v -> sendMessage());

        root.addView(bottom);

        dialog.setContentView(root);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d -> {
            closed = true;
            handler.removeCallbacks(pollTask);
            if (activeInstance == this) {
                activeInstance = null;
            }
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        dialog.show();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }

        loadConversation();
    }

    private void loadConversation() {
        new Thread(() -> {
            try {
                JSONObject result = request("GET", "/support/v1/conversation", null);
                conversationId = result.optString("id", "");
                int unread = result.optInt("unread_count", 0);

                activity.runOnUiThread(() -> {
                    if (closed) return;
                    statusText.setText(unread > 0
                            ? "客服有 " + unread + " 条未读回复"
                            : "在线客服 · 支持文字和图片");
                    loadMessages(true);
                    handler.removeCallbacks(pollTask);
                    handler.postDelayed(pollTask, 5000);
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!closed) {
                        statusText.setText("连接失败，请检查登录状态后重试");
                        addSystemMessage("暂时无法连接客服，请稍后重新打开。");
                    }
                });
            }
        }).start();
    }

    private void loadMessages(boolean force) {
        if (closed || conversationId.isEmpty()) return;
        if (busy && !force) return;
        busy = true;

        new Thread(() -> {
            try {
                JSONArray array = requestArray("GET", "/support/v1/messages");
                java.util.ArrayList<MessageItem> items = new java.util.ArrayList<>();

                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item == null) continue;

                    MessageItem message = new MessageItem();
                    message.role = item.optString("sender_role", "user");
                    message.content = item.optString("content", "");
                    String type = item.optString("message_type", "text");
                    message.imageKey = item.optString("image_key", "");

                    if ("image".equalsIgnoreCase(type) && !message.imageKey.isEmpty()) {
                        message.thumbnail = imageCache.get(message.imageKey);
                        if (message.thumbnail == null) {
                            try {
                                byte[] bytes = fetchImage(message.imageKey);
                                message.thumbnail = decodeThumbnail(bytes);
                                if (message.thumbnail != null) {
                                    imageCache.put(message.imageKey, message.thumbnail);
                                    trimImageCache();
                                }
                            } catch (Exception ignored) {
                                message.thumbnail = null;
                            }
                        }
                    }
                    items.add(message);
                }

                activity.runOnUiThread(() -> {
                    if (closed) return;
                    messageList.removeAllViews();
                    lastMessageId = "";

                    for (int i = 0; i < items.size(); i++) {
                        MessageItem item = items.get(i);
                        if (!item.imageKey.isEmpty()) {
                            addImageMessage(item.role, item.imageKey, item.thumbnail);
                        } else {
                            addMessage(item.role, item.content);
                        }
                        if (i < array.length()) {
                            JSONObject source = array.optJSONObject(i);
                            if (source != null) {
                                String id = source.optString("id", "");
                                if (!id.isEmpty()) lastMessageId = id;
                            }
                        }
                    }

                    if (items.isEmpty()) {
                        addSystemMessage("您好，有问题可以在这里留言，客服会尽快回复。");
                    }
                    scrollToBottom();
                    statusText.setText("在线客服 · 支持文字和图片");
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!closed) statusText.setText("消息刷新失败，稍后自动重试");
                });
            } finally {
                busy = false;
            }
        }).start();
    }

    private void sendMessage() {
        if (busy) {
            Toast.makeText(activity, "正在处理，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }

        String content = input.getText().toString().trim();
        if (content.isEmpty()) {
            Toast.makeText(activity, "请输入消息内容", Toast.LENGTH_SHORT).show();
            return;
        }
        if (content.length() > 2000) {
            Toast.makeText(activity, "消息不能超过 2000 字", Toast.LENGTH_SHORT).show();
            return;
        }
        if (conversationId.isEmpty()) {
            Toast.makeText(activity, "客服连接中，请稍后再发", Toast.LENGTH_SHORT).show();
            return;
        }

        busy = true;
        setComposerEnabled(false);

        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("content", content);
                request("POST", "/support/v1/messages", body);

                activity.runOnUiThread(() -> {
                    if (closed) return;
                    input.setText("");
                    Toast.makeText(activity, "发送成功", Toast.LENGTH_SHORT).show();
                });
                handler.postDelayed(() -> {
                    if (!closed) loadMessages(true);
                }, 300);
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!closed) Toast.makeText(activity, "发送失败，请稍后重试",
                            Toast.LENGTH_SHORT).show();
                });
            } finally {
                busy = false;
                activity.runOnUiThread(() -> {
                    if (!closed) setComposerEnabled(true);
                });
            }
        }).start();
    }

    private void chooseImage() {
        if (busy) {
            Toast.makeText(activity, "正在处理，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        if (conversationId.isEmpty()) {
            Toast.makeText(activity, "客服连接中，请稍后再试", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivityForResult(intent, REQUEST_PICK_IMAGE);
        } catch (Exception e) {
            Toast.makeText(activity, "无法打开图片选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void prepareImage(Uri uri) {
        new Thread(() -> {
            File file = null;
            try {
                String mime = activity.getContentResolver().getType(uri);
                if (mime == null) throw new Exception("无法识别图片格式");
                mime = mime.toLowerCase(java.util.Locale.US);
                if (!"image/jpeg".equals(mime) && !"image/jpg".equals(mime)
                        && !"image/png".equals(mime) && !"image/webp".equals(mime)) {
                    throw new Exception("仅支持 JPG、PNG、WEBP 图片");
                }

                String suffix = "image/png".equals(mime) ? ".png"
                        : ("image/webp".equals(mime) ? ".webp" : ".jpg");
                file = File.createTempFile("support-image-", suffix, activity.getCacheDir());

                try (InputStream in = activity.getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(file)) {
                    if (in == null) throw new Exception("无法读取所选图片");
                    byte[] buffer = new byte[8192];
                    int count;
                    long total = 0;
                    while ((count = in.read(buffer)) != -1) {
                        total += count;
                        if (total > MAX_IMAGE_BYTES) {
                            throw new Exception("图片不能超过 5MB");
                        }
                        out.write(buffer, 0, count);
                    }
                }

                if (file.length() == 0 || !validImageSignature(file, mime)) {
                    throw new Exception("图片文件格式无效");
                }

                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                if (bitmap == null) throw new Exception("图片无法预览");

                File readyFile = file;
                String readyMime = mime;
                activity.runOnUiThread(() -> showImagePreview(readyFile, readyMime, bitmap));
            } catch (Exception e) {
                if (file != null) file.delete();
                String message = e.getMessage() == null ? "图片读取失败" : e.getMessage();
                activity.runOnUiThread(() -> {
                    if (!closed) Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private boolean validImageSignature(File file, String mime) throws Exception {
        byte[] head = new byte[12];
        int length;
        try (InputStream in = new FileInputStream(file)) {
            length = in.read(head);
        }
        if ("image/jpeg".equals(mime) || "image/jpg".equals(mime)) {
            return length >= 3 && (head[0] & 255) == 0xff
                    && (head[1] & 255) == 0xd8 && (head[2] & 255) == 0xff;
        }
        if ("image/png".equals(mime)) {
            return length >= 8 && (head[0] & 255) == 0x89
                    && head[1] == 0x50 && head[2] == 0x4e && head[3] == 0x47;
        }
        if ("image/webp".equals(mime)) {
            return length >= 12 && head[0] == 'R' && head[1] == 'I'
                    && head[2] == 'F' && head[3] == 'F'
                    && head[8] == 'W' && head[9] == 'E'
                    && head[10] == 'B' && head[11] == 'P';
        }
        return false;
    }

    private void showImagePreview(File file, String mime, Bitmap bitmap) {
        if (closed) {
            file.delete();
            return;
        }

        LinearLayout container = new LinearLayout(activity);
        container.setPadding(dp(16), dp(12), dp(16), dp(4));
        container.setOrientation(LinearLayout.VERTICAL);
        TextView hint = text("发送前预览（最大 5MB）", 13, MUTED, false);
        container.addView(hint);

        ImageView preview = new ImageView(activity);
        preview.setImageBitmap(bitmap);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(300));
        imageParams.topMargin = dp(8);
        container.addView(preview, imageParams);

        AlertDialog previewDialog = new AlertDialog.Builder(activity)
                .setTitle("发送图片")
                .setView(container)
                .setNegativeButton("取消", (d, which) -> file.delete())
                .setPositiveButton("发送图片", null)
                .create();
        previewDialog.setOnDismissListener(d -> {
            if (file.exists() && !busy) file.delete();
        });
        previewDialog.setOnShowListener(d -> previewDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (busy) return;
                    previewDialog.dismiss();
                    uploadImage(file, mime);
                }));
        previewDialog.show();
        previewDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (busy) return;
            previewDialog.dismiss();
            uploadImage(file, mime);
        });
    }

    private void uploadImage(File file, String mime) {
        if (closed || !file.exists()) {
            file.delete();
            return;
        }
        busy = true;
        setComposerEnabled(false);

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                String token = auth.getValidAccessToken();
                if (token == null || token.trim().isEmpty()) {
                    throw new Exception("登录已失效，请重新登录");
                }

                String boundary = "----FuLiMaoSupport" + System.currentTimeMillis();
                connection = (HttpURLConnection) new URL(
                        BASE + "/support/v1/messages/image").openConnection();
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Content-Type",
                        "multipart/form-data; boundary=" + boundary);

                String filename = mime.contains("png") ? "support.png"
                        : (mime.contains("webp") ? "support.webp" : "support.jpg");
                try (OutputStream out = connection.getOutputStream();
                     InputStream in = new FileInputStream(file)) {
                    String header = "--" + boundary + "\r\n"
                            + "Content-Disposition: form-data; name=\"file\"; filename=\""
                            + filename + "\"\r\n"
                            + "Content-Type: " + mime + "\r\n\r\n";
                    out.write(header.getBytes("UTF-8"));
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.write(("\r\n--" + boundary + "--\r\n").getBytes("UTF-8"));
                }

                int code = connection.getResponseCode();
                InputStream responseStream = code >= 200 && code < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String response = readStream(responseStream);
                if (code < 200 || code >= 300) {
                    throw new Exception("HTTP " + code + ": " + response);
                }

                activity.runOnUiThread(() -> {
                    if (!closed) Toast.makeText(activity, "图片发送成功",
                            Toast.LENGTH_SHORT).show();
                });
                handler.postDelayed(() -> {
                    if (!closed) loadMessages(true);
                }, 300);
            } catch (Exception e) {
                String message = e.getMessage() == null ? "图片发送失败" : e.getMessage();
                activity.runOnUiThread(() -> {
                    if (!closed) Toast.makeText(activity, "图片发送失败：" + message,
                            Toast.LENGTH_LONG).show();
                });
            } finally {
                if (connection != null) connection.disconnect();
                file.delete();
                busy = false;
                activity.runOnUiThread(() -> {
                    if (!closed) setComposerEnabled(true);
                });
            }
        }).start();
    }

    private void setComposerEnabled(boolean enabled) {
        if (input != null) input.setEnabled(enabled);
        if (sendButton != null) sendButton.setEnabled(enabled);
        if (imageButton != null) imageButton.setEnabled(enabled);
    }

    private byte[] fetchImage(String imageKey) throws Exception {
        String token = auth.getValidAccessToken();
        if (token == null || token.trim().isEmpty()) {
            throw new Exception("登录已失效");
        }

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(
                    BASE + "/support/v1/images/" + imageKey).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Accept", "image/*");

            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("图片读取失败，HTTP " + code);
            }

            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                int total = 0;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_IMAGE_BYTES) throw new Exception("图片大小异常");
                    out.write(buffer, 0, count);
                }
                return out.toByteArray();
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private Bitmap decodeThumbnail(byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 3;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private void trimImageCache() {
        if (imageCache.size() <= 30) return;
        Iterator<String> iterator = imageCache.keySet().iterator();
        while (imageCache.size() > 30 && iterator.hasNext()) {
            imageCache.remove(iterator.next());
        }
    }

    private void addImageMessage(String role, String imageKey, Bitmap thumbnail) {
        boolean fromUser = "user".equalsIgnoreCase(role);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(fromUser ? Gravity.RIGHT : Gravity.LEFT);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView label = text(fromUser ? "我发送的图片" : "客服发送的图片",
                11, MUTED, false);
        label.setPadding(dp(4), 0, dp(4), dp(4));
        row.addView(label);

        ImageView image = new ImageView(activity);
        image.setBackground(round(Color.rgb(49, 40, 76), 12));
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (thumbnail != null) {
            image.setImageBitmap(thumbnail);
        } else {
            image.setImageResource(android.R.drawable.ic_menu_gallery);
            image.setScaleType(ImageView.ScaleType.CENTER);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(190), dp(150));
        image.setLayoutParams(params);
        image.setOnClickListener(v -> showFullImage(imageKey));
        row.addView(image);
        messageList.addView(row);
    }

    private void showFullImage(String imageKey) {
        Toast.makeText(activity, "正在加载图片…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                byte[] bytes = fetchImage(imageKey);
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap == null) throw new Exception("图片无法显示");

                activity.runOnUiThread(() -> {
                    if (closed) return;
                    Dialog imageDialog = new Dialog(activity);
                    ImageView image = new ImageView(activity);
                    image.setImageBitmap(bitmap);
                    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    image.setBackgroundColor(Color.BLACK);
                    image.setOnClickListener(v -> imageDialog.dismiss());
                    imageDialog.setContentView(image);
                    Window window = imageDialog.getWindow();
                    if (window != null) {
                        window.setBackgroundDrawableResource(android.R.color.transparent);
                        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                                WindowManager.LayoutParams.MATCH_PARENT);
                    }
                    imageDialog.show();
                    if (window != null) {
                        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                                WindowManager.LayoutParams.MATCH_PARENT);
                    }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!closed) Toast.makeText(activity, "图片加载失败，请稍后重试",
                            Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private JSONObject request(String method, String path, JSONObject body) throws Exception {
        String token = auth.getValidAccessToken();
        if (token == null || token.trim().isEmpty()) throw new Exception("登录已失效");

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BASE + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            if (body != null) {
                connection.setDoOutput(true);
                byte[] bytes = body.toString().getBytes("UTF-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readStream(stream);
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + response);
            }
            if (response == null || response.trim().isEmpty()) return new JSONObject();
            return new JSONObject(response);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private JSONArray requestArray(String method, String path) throws Exception {
        String token = auth.getValidAccessToken();
        if (token == null || token.trim().isEmpty()) throw new Exception("登录已失效");

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BASE + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Accept", "application/json");

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readStream(stream);
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + response);
            }
            return new JSONArray(response);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readStream(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) builder.append(line);
        }
        return builder.toString();
    }

    private void addMessage(String role, String content) {
        boolean fromUser = "user".equalsIgnoreCase(role);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(fromUser ? Gravity.RIGHT : Gravity.LEFT);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView bubble = text(content, 14, TEXT, false);
        bubble.setPadding(dp(12), dp(9), dp(12), dp(9));
        bubble.setMaxWidth((int) (activity.getResources()
                .getDisplayMetrics().widthPixels * 0.72f));
        bubble.setBackground(round(fromUser
                ? Color.rgb(102, 70, 165) : Color.rgb(49, 40, 76), 16));
        row.addView(bubble);
        messageList.addView(row);
    }

    private void addSystemMessage(String content) {
        TextView message = text(content, 12, MUTED, false);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(8), dp(10), dp(8), dp(10));
        messageList.addView(message);
    }

    private void scrollToBottom() {
        scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(float value) {
        return (int) (value * activity.getResources()
                .getDisplayMetrics().density + 0.5f);
    }
}
