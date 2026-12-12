package com.xingyue.gamebox;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.text.InputType;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;

public class PointsCenterPage {
    private static final String BASE = "https://6.wc3.tech";
    private final Activity activity;
    private final UserAuth auth;
    private final Runnable onBack;
    private TextView balanceView;
    private LinearLayout root;

    private PointsCenterPage(Activity activity, UserAuth auth, Runnable onBack) {
        this.activity = activity;
        this.auth = auth;
        this.onBack = onBack;
    }

    public static void open(Activity activity, UserAuth auth, Runnable onBack) {
        new PointsCenterPage(activity, auth, onBack).show();
    }

    private int dp(float value) {
        return (int)(value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private void show() {
        ScrollView scroll = new ScrollView(activity);
        root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(28));
        root.setBackgroundColor(0xFF100824);
        scroll.addView(root);

        TextView back = text("‹ 返回用户中心", 16, 0xFFD5A7FF);
        root.addView(back);
        back.setOnClickListener(v -> onBack.run());

        TextView title = text("我的积分", 26, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(20);
        root.addView(title, titleParams);

        TextView hint = text("充值比例：1 元 = 1 积分", 14, 0xFFD0B9F0);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = dp(7);
        root.addView(hint, hintParams);

        LinearLayout balanceCard = new LinearLayout(activity);
        balanceCard.setOrientation(LinearLayout.VERTICAL);
        balanceCard.setPadding(dp(20), dp(20), dp(20), dp(20));
        balanceCard.setBackgroundColor(0xFF32165E);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = dp(22);
        root.addView(balanceCard, cardParams);

        TextView label = text("当前积分余额", 15, 0xFFD0B9F0);
        balanceCard.addView(label);
        balanceView = text("正在加载……", 32, Color.WHITE);
        balanceView.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams balanceParams = new LinearLayout.LayoutParams(-1, -2);
        balanceParams.topMargin = dp(8);
        balanceCard.addView(balanceView, balanceParams);

        addAction(root, "充值积分", "使用支付宝或微信支付", () -> showTopupAmountDialog());
        addAction(root, "充值记录", "查看最近的充值订单", () -> loadOrders());
        addAction(root, "刷新余额", "支付完成后可刷新到账情况", () -> loadBalance());

        ((MainActivity)activity).showPageWithBottomNav(scroll, 1);
        loadBalance();
    }

    private void addAction(LinearLayout parent, String title, String subtitle, Runnable action) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(15));
        card.setBackgroundColor(0xFF29134D);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(13);
        parent.addView(card, params);
        TextView heading = text(title, 17, Color.WHITE);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(heading);
        TextView sub = text(subtitle, 13, 0xFFD0B9F0);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(5);
        card.addView(sub, subParams);
        card.setOnClickListener(v -> action.run());
    }

    private String request(String path, String method, JSONObject body) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection)new URL(BASE + path).openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("Authorization", "Bearer " + auth.getValidAccessToken());
            conn.setRequestProperty("Accept", "application/json");
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), "UTF-8");
                writer.write(body.toString());
                writer.flush();
                writer.close();
            }
            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                ? conn.getInputStream() : conn.getErrorStream();
            String response = readStream(stream);
            if (code < 200 || code >= 300) {
                String message = "请求失败（HTTP " + code + "）";
                try {
                    JSONObject error = new JSONObject(response);
                    message = error.optString("message", error.optString("error", message));
                } catch (Exception ignored) {}
                throw new Exception(message);
            }
            return response;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String readStream(InputStream stream) throws Exception {
        if (stream == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
        StringBuilder result = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) result.append(line);
        reader.close();
        return result.toString();
    }

    private void loadBalance() {
        balanceView.setText("正在加载……");
        new Thread(() -> {
            String value = null;
            String error = null;
            try {
                JSONObject data = new JSONObject(request("/points/balance", "GET", null));
                value = data.optString("points", "0.00");
            } catch (Exception e) {
                error = e.getMessage();
            }
            final String finalValue = value;
            final String finalError = error;
            activity.runOnUiThread(() -> {
                if (finalError == null) balanceView.setText(finalValue + " 积分");
                else balanceView.setText("加载失败");
                if (finalError != null) Toast.makeText(activity, finalError, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void showTopupAmountDialog() {
        EditText amount = new EditText(activity);
        amount.setSingleLine(true);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setHint("请输入充值金额，最低 1 元");
        int pad = dp(16);
        amount.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(activity)
            .setTitle("充值积分")
            .setMessage("1 元 = 1 积分")
            .setView(amount)
            .setPositiveButton("下一步", (dialog, which) -> {
                try {
                    BigDecimal yuan = new BigDecimal(amount.getText().toString().trim());
                    long cents = yuan.movePointRight(2).longValueExact();
                    if (cents < 100) throw new Exception("充值金额不能低于 1 元");
                    choosePaymentMethod(cents);
                } catch (Exception e) {
                    Toast.makeText(activity,
                        e.getMessage() == null ? "请输入最多两位小数的金额" : e.getMessage(),
                        Toast.LENGTH_LONG).show();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void choosePaymentMethod(long cents) {
        String[] labels = {"支付宝", "微信支付"};
        String[] values = {"alipay", "wechat"};
        new AlertDialog.Builder(activity)
            .setTitle("选择充值方式")
            .setItems(labels, (dialog, which) -> createTopupOrder(cents, values[which]))
            .setNegativeButton("取消", null)
            .show();
    }

    private void createTopupOrder(long cents, String method) {
        new Thread(() -> {
            String checkoutUrl = null;
            String error = null;
            try {
                JSONObject body = new JSONObject();
                body.put("amount_cents", cents);
                body.put("payment_method", method);
                JSONObject order = new JSONObject(request("/points/topup/orders", "POST", body));
                String orderNo = order.optString("order_no", "");
                if (orderNo.isEmpty()) throw new Exception("服务器没有返回充值订单号");

                JSONObject tokenBody = new JSONObject();
                tokenBody.put("order_no", orderNo);
                JSONObject checkout = new JSONObject(
                    request("/points/topup/checkout-token", "POST", tokenBody));
                checkoutUrl = checkout.optString("checkout_url", "");
                if (checkoutUrl.isEmpty()) throw new Exception("服务器没有返回支付链接");
            } catch (Exception e) {
                error = e.getMessage() == null ? "创建充值订单失败" : e.getMessage();
            }
            final String finalUrl = checkoutUrl;
            final String finalError = error;
            activity.runOnUiThread(() -> {
                if (finalError != null) {
                    new AlertDialog.Builder(activity).setTitle("充值未成功")
                        .setMessage(finalError).setPositiveButton("知道了", null).show();
                    return;
                }
                openCheckoutWebView(finalUrl);
            });
        }).start();
    }

    // 在 App 内打开服务器收银台；checkout token 位于 URL fragment 中，由收银台页面的 JavaScript 读取。
    private void openCheckoutWebView(String checkoutUrl) {
        try {
            Uri checkoutUri = Uri.parse(checkoutUrl);
            if (!"https".equalsIgnoreCase(checkoutUri.getScheme())
                    || !"6.wc3.tech".equalsIgnoreCase(checkoutUri.getHost())
                    || !"/pay/topup/checkout".equals(checkoutUri.getPath())
                    || checkoutUri.getFragment() == null
                    || checkoutUri.getFragment().trim().isEmpty()) {
                throw new Exception("服务器返回的支付链接无效");
            }

            Dialog dialog = new Dialog(activity);
            LinearLayout container = new LinearLayout(activity);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setBackgroundColor(Color.WHITE);

            LinearLayout toolbar = new LinearLayout(activity);
            toolbar.setOrientation(LinearLayout.HORIZONTAL);
            toolbar.setGravity(Gravity.CENTER_VERTICAL);
            toolbar.setPadding(dp(14), dp(10), dp(14), dp(10));
            toolbar.setBackgroundColor(0xFF211A32);

            TextView close = text("关闭", 15, Color.WHITE);
            close.setPadding(dp(8), dp(6), dp(18), dp(6));
            toolbar.addView(close, new LinearLayout.LayoutParams(-2, -2));

            TextView title = text("富利猫积分收银台", 16, Color.WHITE);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

            TextView pageStatus = text("正在加载支付页面…", 12, 0xFFD5A7FF);
            toolbar.addView(pageStatus, new LinearLayout.LayoutParams(-2, -2));
            container.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

            WebView webView = new WebView(activity);
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setJavaScriptCanOpenWindowsAutomatically(true);
            settings.setSupportMultipleWindows(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return handleCheckoutNavigation(view, request.getUrl().toString());
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    return handleCheckoutNavigation(view, url);
                }

                @Override
                public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    pageStatus.setText("正在打开支付页面…");
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    pageStatus.setText("支付页面");
                }
            });

            container.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
            dialog.setContentView(container);
            dialog.setOnDismissListener(d -> {
                webView.stopLoading();
                webView.loadUrl("about:blank");
                webView.removeAllViews();
                webView.destroy();
            });
            close.setOnClickListener(v -> dialog.dismiss());

            dialog.show();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(-1, -1);
                dialog.getWindow().setBackgroundDrawableResource(android.R.color.white);
            }
            webView.loadUrl(checkoutUrl);
        } catch (Exception e) {
            String message = e.getMessage() == null ? "无法打开支付页面" : e.getMessage();
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        }
    }

    // 收银台及支付机构的 HTTPS 页面留在 WebView；支付宝/微信等 App scheme 交给系统处理。
    private boolean handleCheckoutNavigation(WebView view, String url) {
        if (url == null || url.trim().isEmpty()) return true;
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme();
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
            return false;
        }
        try {
            Intent intent;
            if (url.startsWith("intent:")) {
                intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, uri);
            }
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "未找到可处理此支付方式的应用", Toast.LENGTH_LONG).show();
        }
        return true;
    }

    private void loadOrders() {
        new Thread(() -> {
            String message;
            try {
                JSONArray rows = new JSONArray(request("/points/topup/orders", "GET", null));
                if (rows.length() == 0) {
                    message = "暂时没有充值记录";
                } else {
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < rows.length(); i++) {
                        JSONObject row = rows.getJSONObject(i);
                        BigDecimal yuan = BigDecimal.valueOf(row.optLong("amount_cents", 0), 2);
                        String method = "alipay".equals(row.optString("payment_method"))
                            ? "支付宝" : "微信支付";
                        String status = row.optString("status", "");
                        String statusText = "paid".equals(status) ? "已到账"
                            : ("pending".equals(status) ? "待支付" : status);
                        out.append(yuan.toPlainString()).append(" 元 / ")
                            .append(method).append(" / ").append(statusText)
                            .append("\n").append(row.optString("order_no", ""))
                            .append("\n\n");
                    }
                    message = out.toString().trim();
                }
            } catch (Exception e) {
                message = e.getMessage() == null ? "读取充值记录失败" : e.getMessage();
            }
            final String result = message;
            activity.runOnUiThread(() -> new AlertDialog.Builder(activity)
                .setTitle("充值记录").setMessage(result)
                .setPositiveButton("知道了", null).show());
        }).start();
    }
}
