package com.xingyue.gamebox;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class UserCenterPage {

    private static final String BASE = "https://6.wc3.tech";

    private static final int BG = 0xFF100824;
    private static final int CARD = 0xFF32165E;
    private static final int MUTED = 0xFFD0B9F0;
    private static final int WHITE = Color.WHITE;

    private final Activity activity;
    private final UserAuth auth;
    private final Runnable onHome;
    private final Runnable onCategories;

    private TextView nicknameView;

    private String nickname = "富利猫用户";

    private UserCenterPage(
        Activity activity,
        UserAuth auth,
        Runnable onHome,
        Runnable onCategories
    ) {
        this.activity = activity;
        this.auth = auth;
        this.onHome = onHome;
        this.onCategories = onCategories;
    }

    public static void open(
        Activity activity,
        UserAuth auth,
        Runnable onHome,
        Runnable onCategories
    ) {
        new UserCenterPage(
            activity, auth, onHome, onCategories
        ).show();
    }

    private int dp(float value) {
        return (int) (
            value * activity.getResources()
                .getDisplayMetrics().density + 0.5f
        );
    }

    private GradientDrawable gradient(
        int start, int end, int radius
    ) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{start, end}
        );
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), 0xFF8747D5);
        return d;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), 0xFF7440B5);
        return d;
    }

    private TextView text(
        String value, int size, int color
    ) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private void show() {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(24));
        root.setBackgroundColor(BG);

        scroll.addView(root);

        // 使用主页面的全局底部导航
        ((MainActivity) activity).showPageWithBottomNav(
            scroll, 2
        );

        // 顶部品牌区域
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(header);

        LinearLayout brand = new LinearLayout(activity);
        brand.setOrientation(LinearLayout.VERTICAL);
        header.addView(
            brand,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        TextView logo = text("🌙  富利猫", 25, WHITE);
        logo.setTypeface(null, Typeface.BOLD);
        brand.addView(logo);

        TextView slogan = text(
            "发现更多精彩内容  ✨", 14, MUTED
        );
        LinearLayout.LayoutParams sloganParams =
            new LinearLayout.LayoutParams(-2, -2);
        sloganParams.topMargin = dp(5);
        brand.addView(slogan, sloganParams);

        // 用户信息大卡片
        LinearLayout userCard = new LinearLayout(activity);
        userCard.setOrientation(LinearLayout.VERTICAL);
        userCard.setPadding(dp(17), dp(18), dp(17), dp(14));
        userCard.setBackground(gradient(
            0xFF421B85, 0xFF211044, 22
        ));

        LinearLayout.LayoutParams userParams =
            new LinearLayout.LayoutParams(-1, -2);
        userParams.topMargin = dp(24);
        root.addView(userCard, userParams);

        LinearLayout userTop = new LinearLayout(activity);
        userTop.setGravity(Gravity.CENTER_VERTICAL);
        userCard.addView(userTop);

        MoonAvatar avatar = new MoonAvatar(activity);
        LinearLayout.LayoutParams avatarParams =
            new LinearLayout.LayoutParams(dp(90), dp(90));
        userTop.addView(avatar, avatarParams);

        LinearLayout userInfo = new LinearLayout(activity);
        userInfo.setOrientation(LinearLayout.VERTICAL);
        userInfo.setPadding(dp(14), 0, 0, 0);
        userTop.addView(
            userInfo,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        LinearLayout nameRow = new LinearLayout(activity);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        userInfo.addView(nameRow);

        nicknameView = text(nickname, 21, WHITE);
        nicknameView.setTypeface(null, Typeface.BOLD);
        nameRow.addView(nicknameView);

        TextView email = text(
            auth.getEmail(), 14, 0xFFE0C9FF
        );
        LinearLayout.LayoutParams emailParams =
            new LinearLayout.LayoutParams(-1, -2);
        emailParams.topMargin = dp(10);
        userInfo.addView(email, emailParams);

        TextView arrow = text("›", 34, 0xFFE6C8FF);
        userTop.addView(arrow);

        // 两列功能区
        LinearLayout row1 = createMenuRow(root);

        addMenu(row1, "💰", "推广赚钱",
    "邀请码 · 推广收益 · 提现", () ->
        ReferralCenterPage.open(
            activity, auth, () -> show()
        ));

        addMenu(row1, "👤", "我的资料",
            "编辑个人信息", () ->
                UserProfilePage.open(
                    activity, auth, () -> show()
                ));

        LinearLayout row2 = createMenuRow(root);

                addMenu(row2, "💬", "联系客服",
            "在线咨询客服", () ->
                CustomerServicePage.open(activity, auth));

        addMenu(row2, "⭐", "我的收藏",
            "管理收藏", () -> showFavorites());

        LinearLayout row3 = createMenuRow(root);
        addMenu(row3, "✨", "我的积分",
            "积分余额 · 充值 · 充值记录", () ->
                PointsCenterPage.open(activity, auth, () -> show()));

        // 退出登录
        TextView logout = text(
            "⇥  退出登录", 19, 0xFFFF8EBB
        );
        logout.setTypeface(null, Typeface.BOLD);
        logout.setGravity(Gravity.CENTER);
        logout.setBackground(gradient(
            0xFF3D1A70, 0xFF241044, 18
        ));

        LinearLayout.LayoutParams logoutParams =
            new LinearLayout.LayoutParams(-1, dp(66));
        logoutParams.topMargin = dp(22);
        root.addView(logout, logoutParams);

        logout.setOnClickListener(v -> confirmLogout());

        loadProfile();
    }


    // 打开当前登录用户的云端收藏列表
    private void showFavorites() {
        MainActivity main = (MainActivity) activity;

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(24));
        root.setBackgroundColor(BG);
        scroll.addView(root);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header);

        TextView back = text("‹ 返回", 17, 0xFFE6C8FF);
        back.setPadding(dp(4), dp(8), dp(16), dp(8));
        header.addView(back);
        back.setOnClickListener(v -> show());

        TextView title = text("我的收藏", 24, WHITE);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleParams =
            new LinearLayout.LayoutParams(0, -2, 1);
        header.addView(title, titleParams);

        TextView subtitle = text(
            "收藏内容会保存在你的账号中", 13, MUTED
        );
        LinearLayout.LayoutParams subtitleParams =
            new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.topMargin = dp(10);
        root.addView(subtitle, subtitleParams);

        LinearLayout items = new LinearLayout(activity);
        items.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams itemsParams =
            new LinearLayout.LayoutParams(-1, -2);
        itemsParams.topMargin = dp(18);
        root.addView(items, itemsParams);

        main.showPageWithBottomNav(scroll, 1);
        loadFavorites(items);
    }

    // 从富利猫服务器读取收藏记录
    private void loadFavorites(LinearLayout items) {
        items.removeAllViews();

        TextView loading = text("正在加载收藏……", 15, MUTED);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(0, dp(35), 0, dp(35));
        items.addView(loading);

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String userId = auth.getUserId();
                String token = auth.getValidAccessToken();

                if (userId == null || userId.trim().isEmpty()
                    || token == null || token.trim().isEmpty()) {
                    activity.runOnUiThread(() -> {
                        items.removeAllViews();
                        showFavoritesMessage(items, "请先登录账号，再查看收藏。");
                    });
                    return;
                }

                String query = BASE
                    + "/rest/v1/user_favorites"
                    + "?select=game_id"
                    + "&user_id=eq." + Uri.encode(userId)
                    + "&order=created_at.desc";

                URL url = new URL(query);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty(
                    "Authorization", "Bearer " + token
                );
                conn.setRequestProperty("Accept", "application/json");

                int code = conn.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                    ? conn.getInputStream() : conn.getErrorStream();
                String response = stream == null ? "" : readStream(stream);

                if (code < 200 || code >= 300) {
                    final int errorCode = code;
                    activity.runOnUiThread(() -> {
                        items.removeAllViews();
                        showFavoritesMessage(
                            items, "读取收藏失败，请稍后重试。\n错误代码：" + errorCode
                        );
                    });
                    return;
                }

                JSONArray rows = new JSONArray(response);
                java.util.ArrayList<MainActivity.Game> result =
                    new java.util.ArrayList<>();

                // 新服务器返回收藏的 game_id，再与主页面已加载的游戏列表匹配。
                MainActivity main = (MainActivity) activity;

                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.optJSONObject(i);
                    if (row == null) continue;

                    long gameId = row.optLong("game_id", -1);
                    if (gameId <= 0) continue;

                    for (MainActivity.Game game : main.games) {
                        if (game.id == gameId) {
                            result.add(game);
                            break;
                        }
                    }
                }

                activity.runOnUiThread(() -> {
                    items.removeAllViews();

                    if (result.isEmpty()) {
                        showFavoritesMessage(
                            items,
                            "还没有收藏内容。\n去首页发现喜欢的内容吧！"
                        );
                        return;
                    }

                    for (MainActivity.Game game : result) {
                        addFavoriteItem(items, game, main);
                    }
                });

            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    items.removeAllViews();
                    showFavoritesMessage(
                        items, "暂时无法连接收藏服务，请检查网络后重试。"
                    );
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void showFavoritesMessage(LinearLayout items, String message) {
        TextView empty = text(message, 15, MUTED);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(18), dp(38), dp(18), dp(38));
        empty.setBackground(shape(CARD, 16));
        items.addView(
            empty,
            new LinearLayout.LayoutParams(-1, -2)
        );
    }

    // 收藏游戏卡片：点击卡片进入详情，点击按钮取消收藏
    private void addFavoriteItem(
        LinearLayout parent,
        MainActivity.Game game,
        MainActivity main
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(shape(CARD, 16));

        LinearLayout.LayoutParams cardParams =
            new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(12);
        parent.addView(card, cardParams);

        FrameLayout cover = main.createCover(
            "🎮", game.coverUrl, main.dp(76), main.dp(76)
        );
        card.addView(
            cover,
            new LinearLayout.LayoutParams(dp(76), dp(76))
        );

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, dp(5), 0);
        card.addView(
            info,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        TextView name = text(game.name, 16, WHITE);
        name.setTypeface(null, Typeface.BOLD);
        info.addView(name);
        String category = game.type == null || game.type.trim().isEmpty()
            ? "" : game.type;
        TextView type = text(category, 12, MUTED);
        LinearLayout.LayoutParams typeParams =
            new LinearLayout.LayoutParams(-1, -2);
        typeParams.topMargin = dp(7);
        info.addView(type, typeParams);

        TextView open = text("查看详情 ›", 12, 0xFFFFD77D);
        LinearLayout.LayoutParams openParams =
            new LinearLayout.LayoutParams(-1, -2);
        openParams.topMargin = dp(7);
        info.addView(open, openParams);

        TextView remove = text("取消收藏", 12, 0xFFFFA6C8);
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(dp(9), dp(9), dp(9), dp(9));
        remove.setBackground(shape(0xFF49204F, 18));
        card.addView(remove);

        View.OnClickListener detailClick = v -> {
            int index = -1;
            for (int i = 0; i < main.games.size(); i++) {
                if (main.games.get(i).id == game.id) {
                    index = i;
                    break;
                }
            }

            if (index >= 0) {
                main.showDetail(index);
            } else {
                showMessage(
                    "暂时无法打开",
                    "这项内容目前不在列表中，请返回首页刷新后再试。"
                );
            }
        };

        cover.setOnClickListener(detailClick);
        info.setOnClickListener(detailClick);
        name.setOnClickListener(detailClick);
        open.setOnClickListener(detailClick);

        remove.setOnClickListener(v ->
            removeFavorite(game, parent, main)
        );
    }

    // 从云端删除当前用户的指定收藏
    private void removeFavorite(
        MainActivity.Game game,
        LinearLayout items,
        MainActivity main
    ) {
        new AlertDialog.Builder(activity)
            .setTitle("取消收藏")
            .setMessage("确定要取消收藏《" + game.name + "》吗？")
            .setNegativeButton("再想想", null)
            .setPositiveButton("确定", (dialog, which) -> {
                new Thread(() -> {
                    HttpURLConnection conn = null;
                    try {
                        String userId = auth.getUserId();
                        String token = auth.getValidAccessToken();

                        String query = BASE
                            + "/rest/v1/user_favorites"
                            + "?user_id=eq." + Uri.encode(userId)
                            + "&game_id=eq." + game.id;

                        URL url = new URL(query);
                        conn = (HttpURLConnection) url.openConnection();
                        conn.setRequestMethod("DELETE");
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(15000);
                        conn.setRequestProperty(
                            "Authorization", "Bearer " + token
                        );
                        conn.setRequestProperty("Accept", "application/json");

                        int code = conn.getResponseCode();
                        if (code >= 200 && code < 300) {
                            activity.runOnUiThread(() -> {
                                Toast.makeText(
                                    activity, "已取消收藏",
                                    Toast.LENGTH_SHORT
                                ).show();
                                loadFavorites(items);
                            });
                        } else {
                            activity.runOnUiThread(() ->
                                showMessage(
                                    "取消失败",
                                    "暂时无法取消收藏，请稍后重试。\n错误代码：" + code
                                )
                            );
                        }
                    } catch (Exception e) {
                        activity.runOnUiThread(() ->
                            showMessage(
                                "网络连接失败",
                                "暂时无法连接收藏服务，请检查网络后重试。"
                            )
                        );
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                }).start();
            })
            .show();
    }

    private LinearLayout createMenuRow(LinearLayout root) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(-1, dp(112));
        params.topMargin = dp(15);
        root.addView(row, params);

        return row;
    }

    private void addMenu(
        LinearLayout row,
        String icon,
        String title,
        String subtitle,
        Runnable action
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(dp(12), dp(10), dp(7), dp(10));
        card.setBackground(gradient(
            0xFF4A237F, 0xFF29134D, 17
        ));

        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(0, -1, 1);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(card, params);

        TextView iconView = text(icon, 31, WHITE);
        card.addView(iconView);

        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(7), 0, 0, 0);
        card.addView(
            words,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        TextView heading = text(title, 16, WHITE);
        heading.setTypeface(null, Typeface.BOLD);
        words.addView(heading);

        TextView desc = text(subtitle, 12, MUTED);
        LinearLayout.LayoutParams descParams =
            new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = dp(6);
        words.addView(desc, descParams);

        card.setOnClickListener(v -> action.run());
    }

    private void addStat(
        LinearLayout parent,
        String name,
        String number
    ) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        parent.addView(
            item,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        TextView label = text(name, 15, 0xFFE8D7FF);
        item.addView(label);

        TextView value = text(number, 25, WHITE);
        value.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams valueParams =
            new LinearLayout.LayoutParams(-2, -2);
        valueParams.topMargin = dp(3);
        item.addView(value, valueParams);
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show();
    }

    // 从云端读取用户昵称
    private void loadProfile() {
        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                String token = auth.getValidAccessToken();

                URL url = new URL(
                    BASE + "/rest/v1/profiles?id=eq."
                    + Uri.encode(auth.getUserId())
                    + "&select=nickname"
                );

                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty(
                    "Authorization",
                    "Bearer " + token
                );

                int code = conn.getResponseCode();
                if (code != 200) return;

                String result = readStream(conn.getInputStream());
                JSONArray rows = new JSONArray(result);

                if (rows.length() > 0) {
                    JSONObject obj = rows.getJSONObject(0);

                    String newName = obj.optString(
                        "nickname", "富利猫用户"
                    );
                    if ("星月玩家".equals(newName)) {
                        newName = "富利猫用户";
                    }

                    final String displayName = newName;
                    activity.runOnUiThread(() -> {
                        nickname = displayName;
                        nicknameView.setText(nickname);
                    });
                }

            } catch (Exception e) {
                // 读取失败时保留默认显示
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private String readStream(InputStream input)
        throws Exception {

        BufferedReader reader = new BufferedReader(
            new InputStreamReader(input, "UTF-8")
        );

        StringBuilder result = new StringBuilder();
        String line;

        while ((line = reader.readLine()) != null) {
            result.append(line);
        }

        reader.close();
        return result.toString();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(activity)
            .setTitle("退出登录")
            .setMessage("确定要退出当前账号吗？")
            .setPositiveButton("退出", (dialog, which) -> {
                new Thread(() -> {
                    auth.logout();
                    activity.runOnUiThread(() -> {
                        Toast.makeText(
                            activity,
                            "已退出登录",
                            Toast.LENGTH_SHORT
                        ).show();
                        onHome.run();
                    });
                }).start();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    // 绘制紫色星空圆环与金色月亮默认头像
    private class MoonAvatar extends View {
        private final Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG
        );

        public MoonAvatar(Activity context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float r = Math.min(w, h) * 0.46f;

            paint.setShader(new LinearGradient(
                0, 0, w, h,
                0xFF35105F, 0xFF170A35,
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(0xFFDDAAFF);
            canvas.drawCircle(cx, cy, r - dp(2), paint);
            paint.setStyle(Paint.Style.FILL);

            paint.setColor(0xFFFFD66E);
            canvas.drawCircle(
                cx - r * 0.05f, cy,
                r * 0.53f, paint
            );

            paint.setColor(0xFF35105F);
            canvas.drawCircle(
                cx + r * 0.23f, cy - r * 0.19f,
                r * 0.46f, paint
            );

            paint.setColor(0xFFFFE28A);
            float sx = cx + r * 0.43f;
            float sy = cy - r * 0.30f;
            PathStar(canvas, sx, sy, r * 0.17f);

            paint.setColor(0xFFFFE9B0);
            canvas.drawCircle(
                cx - r * 0.48f, cy - r * 0.48f,
                dp(1.5f), paint
            );
        }

        private void PathStar(
            Canvas canvas, float x, float y, float size
        ) {
            android.graphics.Path path =
                new android.graphics.Path();
            path.moveTo(x, y - size);
            path.lineTo(x + size * 0.25f, y - size * 0.25f);
            path.lineTo(x + size, y);
            path.lineTo(x + size * 0.25f, y + size * 0.25f);
            path.lineTo(x, y + size);
            path.lineTo(x - size * 0.25f, y + size * 0.25f);
            path.lineTo(x - size, y);
            path.lineTo(x - size * 0.25f, y - size * 0.25f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
                    }
