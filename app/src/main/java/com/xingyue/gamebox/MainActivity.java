package com.xingyue.gamebox;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.MotionEvent;
import android.text.InputType;
import android.widget.*;
import android.text.TextWatcher;
import android.text.Editable;
import android.util.TypedValue;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.LinkedHashSet;

public class MainActivity extends Activity {

    LinearLayout list;
    LinearLayout categoryBar;
    EditText search;
    TextView status;
    String category = "全部";
    boolean loading = true;
    boolean refreshingByGesture = false;

    private final Handler supportBadgeHandler = new Handler(Looper.getMainLooper());
    private TextView supportNavBadge;
    private boolean supportBadgeRequestRunning = false;
    private final Runnable supportBadgePoll = new Runnable() {
        @Override public void run() {
            refreshSupportUnreadCount();
            supportBadgeHandler.postDelayed(this, 10000);
        }
    };

    ArrayList<Game> games = new ArrayList<>();

        String latestAnnouncementTitle = "";
    String latestAnnouncementContent = "";

    UserAuth userAuth;

    TextView gameActionButton;
Game currentDetailGame;

    boolean waitingForPaymentReturn = false;

    boolean purchaseStatusError = false;

    final String API_BASE = "https://6.wc3.tech";

    int purple = Color.rgb(19,14,35);

    class PullToRefreshScrollView extends ScrollView {
        float downY;

        PullToRefreshScrollView() {
            super(MainActivity.this);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downY = event.getY();
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                float distance = event.getY() - downY;

                if (getScrollY() == 0 &&
                    distance > dp(90) &&
                    !loading) {

                    refreshingByGesture = true;
                    loadGames();
                }
            }

            return super.onTouchEvent(event);
        }
    }

    static class Game {
        long id = -1;
        String name = "";
        String description = "";
        String type = "其他";
        String version = "";
        String fileSize = "";
        String coverUrl = "";
        String downloadUrl = "";
        int priceCents = 0;
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        userAuth = new UserAuth(this);

        captureInstallCodeFromIntent(getIntent());
        captureInstallCodeFromClipboard();

        getWindow().setStatusBarColor(purple);
        getWindow().setNavigationBarColor(purple);

                home();
        loadGames();
        // 富利猫使用独立的版本记录，避免误提示其他应用的 APK。
        loadAnnouncements();
    }

    // 从已安装 App 打开的邀请链接中读取安装识别码。
    private void captureInstallCodeFromIntent(Intent intent) {
        if (intent == null || userAuth == null) return;
        Uri data = intent.getData();
        if (data == null) return;
        String code = data.getQueryParameter("install_code");
        if (code == null || code.trim().isEmpty()) return;

        String previous = userAuth.getPendingInstallCode();
        userAuth.setPendingInstallCode(code);
        if (!userAuth.getPendingInstallCode().isEmpty()
                && !userAuth.getPendingInstallCode().equals(previous)) {
            Toast.makeText(
                this,
                "已识别邀请链接，注册时将自动绑定邀请人",
                Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureInstallCodeFromIntent(intent);
    }

        // 首次启动时读取网页下载按钮复制的安装识别码。
    private void captureInstallCodeFromClipboard() {
        if (userAuth == null ||
            !userAuth.getPendingInstallCode().isEmpty()) {
            return;
        }

        try {
            android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);

            if (clipboard == null ||
                !clipboard.hasPrimaryClip()) {
                return;
            }

            android.content.ClipData clip =
                clipboard.getPrimaryClip();

            if (clip == null || clip.getItemCount() == 0) {
                return;
            }

            CharSequence text =
                clip.getItemAt(0).coerceToText(this);

            if (text == null) return;

            String code = text.toString().trim();

            if (code.matches(
                "(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
            )) {
                userAuth.setPendingInstallCode(code);

                Toast.makeText(
                    this,
                    "已识别邀请安装信息，注册时将自动绑定邀请人",
                    Toast.LENGTH_LONG
                ).show();
            }

        } catch (Exception ignored) {
        }
    }

    // 未登录时统一拦截需要账号的功能操作。
    boolean requireLoginForFeature() {
        if (userAuth != null && userAuth.isLoggedIn()) return true;
        new AlertDialog.Builder(this)
            .setTitle("需要注册登录")
            .setMessage("请先注册登录再使用app")
            .setPositiveButton("注册登录", (dialog, which) -> showUserCenter())
            .setNegativeButton("取消", null)
            .show();
        return false;
    }

    // 全局固定底部导航：首页、分类、客服、用户中心
    public void showPageWithBottomNav(View content, int selectedTab) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(purple);
        container.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setBackgroundColor(0xFF211A32);
        String[] titles = {"首页", "游戏分类", "客服", "用户中心"};

        for (int i = 0; i < titles.length; i++) {
            final int tab = i;
            FrameLayout tabFrame = new FrameLayout(this);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(5), 0, dp(3));
            int itemColor = selectedTab == tab ? 0xFFD5A7FF : 0xFFB9AED5;
            item.addView(new NavIconView(tab, itemColor),
                new LinearLayout.LayoutParams(dp(25), dp(25)));
            TextView caption = label(titles[i], 11, itemColor);
            caption.setGravity(Gravity.CENTER);
            caption.setSingleLine(true);
            LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, -2);
            captionParams.topMargin = dp(2);
            item.addView(caption, captionParams);
            tabFrame.addView(item, new FrameLayout.LayoutParams(-1, -1));

            if (tab == 2) {
                supportNavBadge = label("", 10, Color.WHITE);
                supportNavBadge.setGravity(Gravity.CENTER);
                supportNavBadge.setTypeface(null, Typeface.BOLD);
                supportNavBadge.setPadding(dp(4), 0, dp(4), 0);
                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setColor(0xFFE53945);
                badgeBg.setCornerRadius(dp(20));
                supportNavBadge.setBackground(badgeBg);
                supportNavBadge.setMinWidth(dp(17));
                supportNavBadge.setMinHeight(dp(17));
                supportNavBadge.setVisibility(View.GONE);
                FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    -2, dp(17), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                badgeParams.leftMargin = dp(20);
                badgeParams.topMargin = dp(1);
                tabFrame.addView(supportNavBadge, badgeParams);
            }

            nav.addView(tabFrame, new LinearLayout.LayoutParams(0, -1, 1));
            tabFrame.setOnClickListener(v -> {
                if (tab == 2) {
                    if (!requireLoginForFeature()) return;
                    CustomerServicePage.open(this, userAuth);
                    supportBadgeHandler.postDelayed(this::refreshSupportUnreadCount, 1200);
                    return;
                }
                if (!requireLoginForFeature()) return;
                if (tab == 0) home();
                else if (tab == 1) showCategories();
                else showUserCenter();
            });
        }
        container.addView(nav, new LinearLayout.LayoutParams(-1, dp(62)));
        setContentView(container);
        refreshSupportUnreadCount();
    }

    private void refreshSupportUnreadCount() {
        if (supportNavBadge == null) return;
        if (userAuth == null || !userAuth.isLoggedIn()) {
            supportNavBadge.setVisibility(View.GONE);
            return;
        }
        if (supportBadgeRequestRunning) return;
        supportBadgeRequestRunning = true;
        new Thread(() -> {
            HttpURLConnection conn = null;
            int unread = -1;
            try {
                String token = userAuth.getValidAccessToken();
                if (token == null || token.trim().isEmpty()) throw new Exception("登录令牌为空");
                URL url = new URL(API_BASE + "/support/v1/conversation");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
                unread = Math.max(0, new JSONObject(body.toString()).optInt("unread_count", 0));
            } catch (Exception ignored) {
                // 查询失败时保留角标，不影响导航
            } finally {
                if (conn != null) conn.disconnect();
                final int count = unread;
                runOnUiThread(() -> {
                    supportBadgeRequestRunning = false;
                    if (supportNavBadge == null || count < 0) return;
                    if (count > 0) {
                        supportNavBadge.setText(count > 99 ? "99+" : String.valueOf(count));
                        supportNavBadge.setVisibility(View.VISIBLE);
                    } else supportNavBadge.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    private class NavIconView extends View {
        private final int type;
        private final android.graphics.Paint paint = new android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG);
        NavIconView(int type, int color) {
            super(MainActivity.this);
            this.type = type;
            paint.setColor(color);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.8f));
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float w=getWidth(), h=getHeight(), cx=w/2f;
            android.graphics.Path path=new android.graphics.Path();
            android.graphics.RectF rect=new android.graphics.RectF();
            if(type==0) {
                path.moveTo(w*.12f,h*.47f); path.lineTo(cx,h*.12f); path.lineTo(w*.88f,h*.47f);
                path.moveTo(w*.23f,h*.43f); path.lineTo(w*.23f,h*.88f);
                path.lineTo(w*.77f,h*.88f); path.lineTo(w*.77f,h*.43f);
                canvas.drawPath(path,paint); canvas.drawRect(w*.43f,h*.62f,w*.57f,h*.88f,paint);
            } else if(type==1) {
                float l=w*.16f,t=h*.16f,rr=w*.84f,b=h*.84f,g=w*.09f,c=(rr-l-g)/2f;
                canvas.drawRoundRect(l,t,l+c,t+c,dp(2),dp(2),paint);
                canvas.drawRoundRect(l+c+g,t,rr,t+c,dp(2),dp(2),paint);
                canvas.drawRoundRect(l,t+c+g,l+c,b,dp(2),dp(2),paint);
                canvas.drawRoundRect(l+c+g,t+c+g,rr,b,dp(2),dp(2),paint);
            } else if(type==2) {
                rect.set(w*.19f,h*.16f,w*.81f,h*.82f); canvas.drawArc(rect,180,-180,false,paint);
                canvas.drawRoundRect(w*.12f,h*.48f,w*.29f,h*.76f,dp(3),dp(3),paint);
                canvas.drawRoundRect(w*.71f,h*.48f,w*.88f,h*.76f,dp(3),dp(3),paint);
                path.moveTo(w*.80f,h*.75f); path.quadTo(w*.78f,h*.91f,w*.58f,h*.91f);
                canvas.drawPath(path,paint);
            } else {
                canvas.drawCircle(cx,h*.32f,w*.17f,paint);
                rect.set(w*.19f,h*.54f,w*.81f,h*1.02f); canvas.drawArc(rect,180,-180,false,paint);
            }
        }
    }

    // 分类独立页面
    void showCategories() {
        ScrollView scroll = new ScrollView(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(24));
        root.setBackgroundColor(purple);

        scroll.addView(root);

        TextView title = label("✦ 分类", 25, Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView sub = label(
            "选择分类，发现喜欢的内容",
            14,
            0xFFB9AED5
        );

        LinearLayout.LayoutParams subParams =
            new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(8);
        subParams.bottomMargin = dp(24);
        root.addView(sub, subParams);

        LinkedHashSet<String> categories = new LinkedHashSet<>();
        categories.add("全部");

        for (Game game : games) {
            if (game.type != null && !game.type.isEmpty()) {
                categories.add(game.type);
            }
        }

        for (String c : categories) {
            TextView item = label(
                "🎮    " + c + "    ›",
                17,
                Color.WHITE
            );

            item.setPadding(dp(18), dp(18), dp(18), dp(18));
            item.setBackground(shape(0xFF302546));

            LinearLayout.LayoutParams itemParams =
                new LinearLayout.LayoutParams(-1, -2);
            itemParams.bottomMargin = dp(12);

            root.addView(item, itemParams);

            item.setOnClickListener(v -> {
                category = c;
                home();
                updateCategories();
                render();
            });
        }

        if (categories.size() <= 1) {
            TextView empty = label(
                "暂时还没有分类",
                14,
                0xFFB9AED5
            );
            root.addView(empty);
        }

        showPageWithBottomNav(scroll, 1);
    }

    // 用户中心
    void showUserCenter() {
        if (userAuth.isLoggedIn()) {
            UserCenterPage.open(
                this,
                userAuth,
                () -> {
                    home();
                    loadGames();
                },
                () -> showCategories()
            );

        } else {
                        new AlertDialog.Builder(this)
                .setTitle("✦ 欢迎来到 富利猫")
                .setMessage("登录后即可使用用户功能。")
                .setPositiveButton("登录", (dialog, which) -> {
                    showAuthDialog(false);
                })
                .setNeutralButton("一键注册", (dialog, which) -> {
                    oneTapRegister();
                })
                .setNegativeButton("邮箱注册", (dialog, which) -> {
                    showAuthDialog(true);
                })
                .show();
        }
    }

    // 邮箱注册和登录
    void showAuthDialog(boolean register) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(1);
        form.setPadding(
            dp(22), dp(12), dp(22), dp(5)
        );

        EditText emailInput = new EditText(this);
        emailInput.setSingleLine(true);
                emailInput.setHint(
            register ? "请输入邮箱地址" : "请输入邮箱地址或富利猫账号"
        );
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT);
        form.addView(emailInput);

        EditText passwordInput = new EditText(this);
        passwordInput.setSingleLine(true);
        passwordInput.setHint("请输入密码");
        passwordInput.setInputType(
            InputType.TYPE_CLASS_TEXT |
            InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        LinearLayout.LayoutParams passwordParams =
            new LinearLayout.LayoutParams(-1, -2);
        passwordParams.topMargin = dp(10);
        form.addView(passwordInput, passwordParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(register ? "邮箱注册" : "邮箱登录")
            .setView(form)
            .setPositiveButton(
                register ? "注册" : "登录", null
            )
            .setNegativeButton("取消", null)
            .create();

        dialog.setOnShowListener(d -> {
            Button submit = dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            );

            submit.setOnClickListener(v -> {
                String email = emailInput.getText()
                    .toString().trim();

                String password = passwordInput.getText()
                    .toString();

                if (email.isEmpty() || password.isEmpty()) {
                    Toast.makeText(
                        this,
                        "请填写账号和密码",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                        if (register) {
            if (!email.contains("@") ||
                !email.contains(".") ||
                email.contains(" ")) {
                Toast.makeText(
                    this,
                    "请输入正确的邮箱地址",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }
        } else {
            boolean isEmail =
                email.contains("@") &&
                email.contains(".") &&
                !email.contains(" ");

            boolean isXingYueAccount =
                email.matches("(?i)^XY[A-Z0-9]{8}$");

            if (!isEmail && !isXingYueAccount) {
                Toast.makeText(
                    this,
                    "请输入正确的邮箱或富利猫账号",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }
                        }

                if (password.length() < 6) {
                    Toast.makeText(
                        this,
                        "密码至少需要 6 位",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                submit.setEnabled(false);
                submit.setText("请稍候...");

                new Thread(() -> {
                    try {
                        String result;

                        if (register) {
                            result = userAuth.signUp(
                                email, password
                            );
                        } else {
                            result = userAuth.signIn(
                                email, password
                            );
                        }

                        final String message = result;

                        runOnUiThread(() -> {
                            dialog.dismiss();

                            Toast.makeText(
                                this,
                                message,
                                Toast.LENGTH_LONG
                            ).show();

                            if (userAuth.isLoggedIn()) {
                                home();
                                loadGames();
                            }
                        });

                    } catch (Exception e) {
                        String error = e.getMessage();

                        if (error == null ||
                            error.trim().isEmpty()) {
                            error = "操作失败，请检查网络后重试。";
                        }

                        final String message = error;

                        runOnUiThread(() -> {
                            submit.setEnabled(true);
                            submit.setText(
                                register ? "注册" : "登录"
                            );

                            new AlertDialog.Builder(this)
                                .setTitle("操作未成功")
                                .setMessage(message)
                                .setPositiveButton("知道了", null)
                                .show();
                        });
                    }
                }).start();
            });
        });

        dialog.show();
    }

    // 一键注册富利猫账号
    void oneTapRegister() {

        AlertDialog loadingDialog =
            new AlertDialog.Builder(this)
                .setTitle("正在创建富利猫账号")
                .setMessage("请稍候，正在为你生成专属账号...")
                .setCancelable(false)
                .create();

        loadingDialog.show();

        new Thread(() -> {
            try {
                UserAuth.OneTapResult result =
                    userAuth.oneTapRegister();

                runOnUiThread(() -> {
                    loadingDialog.dismiss();

                    LinearLayout layout = new LinearLayout(this);
                    layout.setOrientation(1);
                    layout.setPadding(
                        dp(22), dp(15), dp(22), dp(10)
                    );

                    TextView accountText = new TextView(this);
                    accountText.setText(
                        "富利猫账号：\n" + result.account
                    );
                    accountText.setTextSize(17);
                    layout.addView(accountText);

                    Button copyAccount = new Button(this);
                    copyAccount.setText("复制富利猫账号");
                    layout.addView(copyAccount);

                    TextView passwordText = new TextView(this);
                    passwordText.setText(
                        "\n登录密码：\n" + result.password
                    );
                    passwordText.setTextSize(17);
                    layout.addView(passwordText);

                    Button copyPassword = new Button(this);
                    copyPassword.setText("复制登录密码");
                    layout.addView(copyPassword);

                    TextView notice = new TextView(this);
                    notice.setText(
                        "\n请务必保存好账号和密码！\n" +
                        "更换设备或退出登录后，需要使用这组信息重新登录。"
                    );
                    notice.setTextSize(14);
                    layout.addView(notice);

                    copyAccount.setOnClickListener(v -> {
                        android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);

                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                "富利猫账号", result.account
                            )
                        );

                        Toast.makeText(
                            this, "账号已复制",
                            Toast.LENGTH_SHORT
                        ).show();
                    });

                    copyPassword.setOnClickListener(v -> {
                        android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);

                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                "登录密码", result.password
                            )
                        );

                        Toast.makeText(
                            this, "密码已复制",
                            Toast.LENGTH_SHORT
                        ).show();
                    });

                    new AlertDialog.Builder(this)
                        .setTitle("✦ 富利猫账号创建成功")
                        .setView(layout)
                        .setCancelable(false)
                        .setPositiveButton("进入盒子", (dialog, which) -> {
                            home();
                            loadGames();
                        })
                        .show();
                });

            } catch (Exception e) {
                String error = e.getMessage();

                if (error == null || error.trim().isEmpty()) {
                    error = "注册失败，请检查网络后重试。";
                }

                final String message = error;

                runOnUiThread(() -> {
                    loadingDialog.dismiss();

                    new AlertDialog.Builder(this)
                        .setTitle("一键注册失败")
                        .setMessage(message)
                        .setPositiveButton("知道了", null)
                        .show();
                });
            }
        }).start();
    }

    // 检查 APP 更新
    void checkForUpdate() {
        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                URL url = new URL(
                    API_BASE +
                    "/rest/v1/app_releases?select=version,version_code,release_notes,apk_url&is_latest=eq.true&order=created_at.desc&limit=1"
                );

                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("Accept", "application/json");

                int responseCode = conn.getResponseCode();

                if (responseCode != 200) return;

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        conn.getInputStream(), "UTF-8"
                    )
                );

                StringBuilder result = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    result.append(line);
                }

                reader.close();

                JSONArray array =
                    new JSONArray(result.toString());

                if (array.length() == 0) return;
                JSONObject release = array.getJSONObject(0);

                String version =
                    release.optString("version", "");

                int serverCode =
                    release.optInt("version_code", 0);

                String notes =
                    release.optString("release_notes", "");

                String apkUrl =
                    release.optString("apk_url", "");

                int currentCode =
                    getPackageManager()
                    .getPackageInfo(getPackageName(), 0)
                    .versionCode;

                if (serverCode > currentCode &&
                    !apkUrl.isEmpty()) {

                    runOnUiThread(() -> {
                        showUpdateDialog(version, notes, apkUrl);
                    });
                }

            } catch (Exception e) {
                // 检查失败不影响正常使用
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    // 显示更新提示
    void showUpdateDialog(
        String version,
        String notes,
        String apkUrl
    ) {
        if (isFinishing()) return;

        if (notes == null || notes.trim().isEmpty()) {
            notes = "优化功能，修复已知问题";
        }

        new AlertDialog.Builder(this)
            .setTitle("✦ 发现新版本 " + version)
            .setMessage(
                "富利猫有新版本可以更新！\n\n" +
                "更新内容：\n" + notes +
                "\n\n是否立即下载更新？"
            )
            .setPositiveButton("立即更新", (dialog, which) -> {
                try {
                    Intent intent = new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(apkUrl)
                    );
                    startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(
                        this,
                        "无法打开下载链接",
                        Toast.LENGTH_SHORT
                    ).show();
                }
            })
            .setNegativeButton("稍后再说", null)
            .show();
    }

    GradientDrawable shape(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(22);
        return d;
    }

    TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    int dp(float value) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            getResources().getDisplayMetrics()
        );
    }

    // 格式化游戏积分价格：后台价格数值按积分显示
    String formatGamePrice(int priceCents) {
        if (priceCents <= 0) return "免费";
        return String.format(
            java.util.Locale.US, "%.2f", priceCents / 100.0
        ) + " 积分";
    }

    // 在线加载封面图片
    void loadCover(ImageView image, String imageUrl) {
        if (imageUrl == null || imageUrl.trim().isEmpty()) return;

        image.setTag(imageUrl);

        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                URL url = new URL(imageUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setRequestMethod("GET");

                try (InputStream stream = conn.getInputStream()) {
                    Bitmap bitmap = BitmapFactory.decodeStream(stream);

                    if (bitmap != null) {
                        runOnUiThread(() -> {
                            if (imageUrl.equals(image.getTag())) {
                                image.setImageBitmap(bitmap);
                            }
                        });
                    }
                }

            } catch (Exception e) {
                // 图片加载失败时保留默认图标
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    // 创建带默认图标的封面
    FrameLayout createCover(
        String iconText,
        String coverUrl,
        int width,
        int height
    ) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(shape(0xFF49346C));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);

        FrameLayout.LayoutParams imageParams =
            new FrameLayout.LayoutParams(-1, -1);

        frame.addView(image, imageParams);

        TextView fallback = label(iconText, 35, Color.WHITE);
        fallback.setGravity(Gravity.CENTER);

        FrameLayout.LayoutParams fallbackParams =
            new FrameLayout.LayoutParams(-1, -1);

        frame.addView(fallback, fallbackParams);

        if (coverUrl != null && !coverUrl.isEmpty()) {
            image.setTag(coverUrl);

            new Thread(() -> {
                HttpURLConnection conn = null;

                try {
                    URL url = new URL(coverUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(12000);

                    try (InputStream stream = conn.getInputStream()) {
                        Bitmap bitmap =
                            BitmapFactory.decodeStream(stream);

                        if (bitmap != null) {
                            runOnUiThread(() -> {
                                if (coverUrl.equals(image.getTag())) {
                                    image.setImageBitmap(bitmap);
                                    fallback.setVisibility(View.GONE);
                                }
                            });
                        }
                    }

                } catch (Exception e) {
                    // 保留默认图标
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }).start();
        }

        frame.setLayoutParams(
            new LinearLayout.LayoutParams(width, height)
        );

        return frame;
    }

    // 加载游戏列表
    void loadGames() {
        loading = true;
        render();

        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                URL url = new URL(
                    API_BASE +
                    "/rest/v1/games?select=id,title,description,category,version,file_size,cover_url,download_url,is_active,sort_order,price_cents&is_active=eq.true&order=sort_order.asc"
                );

                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("Accept", "application/json");

                int responseCode = conn.getResponseCode();

                if (responseCode != 200) {
                    throw new Exception("服务器返回：" + responseCode);
                }

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        conn.getInputStream(), "UTF-8"
                    )
                );

                StringBuilder result = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    result.append(line);
                }

                reader.close();

                JSONArray array = new JSONArray(result.toString());
                ArrayList<Game> newGames = new ArrayList<>();

                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.getJSONObject(i);

                    Game game = new Game();
                    game.id = obj.optLong("id", -1);
                    game.name = obj.optString("title", "");
                    game.description = obj.optString("description", "");
                    game.type = obj.optString("category", "其他");
                    game.version = obj.optString("version", "");
                    game.fileSize = obj.optString("file_size", "");
                    game.coverUrl = obj.optString("cover_url", "");
                    game.downloadUrl = obj.optString("download_url", "");
                    game.priceCents = obj.optInt("price_cents", 0);

                    if (!game.name.isEmpty()) {
                        newGames.add(game);
                    }
                }

                runOnUiThread(() -> {
                    games.clear();
                    games.addAll(newGames);
                    loading = false;
                    updateCategories();
                    render();

                    if (refreshingByGesture) {
                        refreshingByGesture = false;
                        Toast.makeText(
                            this,
                            "列表已更新",
                            Toast.LENGTH_SHORT
                        ).show();
                    }
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    loading = false;
                    render();
                    refreshingByGesture = false;
                    Toast.makeText(
                        this,
                        "内容加载失败，请检查网络或后台设置",
                        Toast.LENGTH_LONG
                    ).show();
                });

            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

        // 获取最新一条已发布公告
    void loadAnnouncements() {
        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                URL url = new URL(
                    API_BASE + "/announcements/v1/public"
                );

                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("Accept", "application/json");

                if (conn.getResponseCode() != 200) {
                    return;
                }

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        conn.getInputStream(), "UTF-8"
                    )
                );

                StringBuilder result = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    result.append(line);
                }

                reader.close();

                JSONArray array = new JSONArray(result.toString());

                if (array.length() == 0) {
                    return;
                }

                JSONObject obj = array.getJSONObject(0);

                String title = obj.optString("title", "");
                String content = obj.optString("content", "");

                if (title.trim().isEmpty() ||
                    content.trim().isEmpty()) {
                    return;
                }

                runOnUiThread(() -> {
                    String today = new java.text.SimpleDateFormat(
                        "yyyy-MM-dd",
                        java.util.Locale.getDefault()
                    ).format(new java.util.Date());

                    android.content.SharedPreferences prefs =
                        getSharedPreferences(
                            "announcement_settings",
                            MODE_PRIVATE
                        );

                    String hiddenDate = prefs.getString(
                        "hidden_announcement_date", ""
                    );

                    if (!today.equals(hiddenDate)) {
                        showLatestAnnouncement(title, content);
                    }
                });

            } catch (Exception e) {
                // 公告加载失败不影响游戏盒正常使用
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }

// 首页点击公告，直接显示最新公告内容
void showLatestAnnouncementFromServer() {
    new Thread(() -> {
        HttpURLConnection conn = null;

        try {
            URL url = new URL(
                API_BASE + "/announcements/v1/public"
            );

            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty(
                "Accept", "application/json"
            );

            int code = conn.getResponseCode();

            if (code != 200) {
                throw new Exception("HTTP " + code);
            }

            BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                    conn.getInputStream(), "UTF-8"
                )
            );

            StringBuilder result = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                result.append(line);
            }

            reader.close();

            JSONArray array =
                new JSONArray(result.toString());

            runOnUiThread(() -> {
                if (array.length() == 0) {
                    new AlertDialog.Builder(this)
                        .setTitle("📢 公告")
                        .setMessage("暂时没有已发布的公告")
                        .setPositiveButton("知道了", null)
                        .show();
                    return;
                }

                JSONObject item = array.optJSONObject(0);

                if (item == null) return;

                String title = item.optString(
                    "title", "公告"
                );

                String content = item.optString(
                    "content", ""
                );

                showAnnouncementDetail(title, content);
            });

        } catch (Exception e) {
            runOnUiThread(() ->
                Toast.makeText(
                    this,
                    "公告加载失败，请检查网络后重试",
                    Toast.LENGTH_SHORT
                ).show()
            );

        } finally {
            if (conn != null) conn.disconnect();
        }
    }).start();
}

    // 显示公告标题和完整内容
void showAnnouncementDetail(
    String title,
    String content
) {
    new AlertDialog.Builder(this)
        .setTitle("📢 " + title)
        .setMessage(content)
        .setPositiveButton("知道了", null)
        .show();
}
    
    // 显示最新公告弹窗
    void showLatestAnnouncement(String title, String content) {
        android.content.SharedPreferences prefs =
            getSharedPreferences(
                "announcement_settings",
                MODE_PRIVATE
            );

        String today = new java.text.SimpleDateFormat(
            "yyyy-MM-dd",
            java.util.Locale.getDefault()
        ).format(new java.util.Date());

        new AlertDialog.Builder(this)
            .setTitle("📢 " + title)
            .setMessage(content)
            .setCancelable(true)
            .setPositiveButton("今日不再显示", (dialog, which) -> {
                prefs.edit()
                    .putString("hidden_announcement_date", today)
                    .apply();
            })
            .setNegativeButton("关闭", (dialog, which) -> {
                dialog.dismiss();
            })
            .show();
    }

    void home() {
        PullToRefreshScrollView scroll =
            new PullToRefreshScrollView();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(20, 24, 20, 30);
        root.setBackgroundColor(purple);

        scroll.addView(root);

        TextView title = label("✦ 富利猫", 27, Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView sub = label(
            "发现精彩内容 · 开启探索之旅",
            14, 0xFFB9AED5
        );

        LinearLayout.LayoutParams sp =
            new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = 8;
        sp.bottomMargin = 22;
        root.addView(sub, sp);

        TextView refreshHint = label(
            "↓ 下拉页面即可刷新列表",
            12, 0xFFB9AED5
        );

        LinearLayout.LayoutParams refreshHintParams =
            new LinearLayout.LayoutParams(-1, -2);
        refreshHintParams.bottomMargin = 16;
        root.addView(refreshHint, refreshHintParams);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("搜索你喜欢的内容");
        search.setHintTextColor(0xFFB9AED5);
        search.setTextColor(Color.WHITE);
        search.setPadding(18, 10, 18, 10);
        search.setBackground(shape(0xFF302546));
        root.addView(search);

        // 首页快捷入口：公告、推广赚钱、输入邀请码
        LinearLayout shortcutRow = new LinearLayout(this);
        shortcutRow.setOrientation(LinearLayout.HORIZONTAL);
        shortcutRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView announcementButton = label("📢 公告", 14, Color.WHITE);
        TextView referralButton = label("💰 推广赚钱", 14, Color.WHITE);
        TextView bindInviteButton = label("🎟 输入邀请码", 14, Color.WHITE);

        TextView[] shortcutButtons = {
            announcementButton, referralButton, bindInviteButton
        };
        for (TextView shortcut : shortcutButtons) {
            shortcut.setGravity(Gravity.CENTER);
            shortcut.setSingleLine(true);
            shortcut.setPadding(dp(3), dp(6), dp(3), dp(6));
            shortcut.setBackground(shape(0xFF49346C));
        }

        LinearLayout.LayoutParams shortcutParams =
            new LinearLayout.LayoutParams(0, dp(36), 1);
        shortcutRow.addView(announcementButton, shortcutParams);

        LinearLayout.LayoutParams referralParams =
            new LinearLayout.LayoutParams(0, dp(36), 1);
        referralParams.leftMargin = dp(6);
        shortcutRow.addView(referralButton, referralParams);

        LinearLayout.LayoutParams inviteParams =
            new LinearLayout.LayoutParams(0, dp(36), 1);
        inviteParams.leftMargin = dp(6);
        shortcutRow.addView(bindInviteButton, inviteParams);

        LinearLayout.LayoutParams shortcutRowParams =
            new LinearLayout.LayoutParams(-1, -2);
        shortcutRowParams.topMargin = dp(10);
        shortcutRowParams.bottomMargin = dp(10);
        root.addView(shortcutRow, shortcutRowParams);

        announcementButton.setOnClickListener(v -> {
            if (!requireLoginForFeature()) return;
            showLatestAnnouncementFromServer();
        });

        referralButton.setOnClickListener(v -> {
            if (!requireLoginForFeature()) return;
            ReferralCenterPage.open(MainActivity.this, userAuth, () -> home());
        });

        bindInviteButton.setOnClickListener(v -> {
            if (!requireLoginForFeature()) return;
            ReferralCenterPage.openBindInviteFromHome(MainActivity.this, userAuth);
        });

        // 首页不显示分类和筛选栏，直接展示内容列表。
        categoryBar = null;

        TextView gamesTitle = label("热门", 21, Color.WHITE);
        gamesTitle.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams gp =
            new LinearLayout.LayoutParams(-1, -2);
        gp.topMargin = 25;
        gp.bottomMargin = 15;
        root.addView(gamesTitle, gp);

        status = label("正在加载...", 14, 0xFFB9AED5);
        root.addView(status);

        list = new LinearLayout(this);
        list.setOrientation(1);
        root.addView(list);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(
                CharSequence s, int st, int c, int a
            ) {}

            public void onTextChanged(
                CharSequence s, int st, int before, int count
            ) {
                render();
            }

            public void afterTextChanged(Editable e) {}
        });

        render();

        showPageWithBottomNav(scroll, 0);
    }

    void updateCategories() {
        if (categoryBar == null) return;

        categoryBar.removeAllViews();

        LinkedHashSet<String> categories = new LinkedHashSet<>();
        categories.add("全部");

        for (Game game : games) {
            if (!game.type.isEmpty()) {
                categories.add(game.type);
            }
        }

        for (String c : categories) {
            TextView btn = label(c, 12, Color.WHITE);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(12, 12, 12, 12);
            btn.setBackground(shape(
                category.equals(c) ? 0xFF7545B5 : 0xFF49346C
            ));

            LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-2, -2);
            p.rightMargin = 7;
            categoryBar.addView(btn, p);

            btn.setOnClickListener(v -> {
                category = c;
                updateCategories();
                render();
            });
        }
    }

    String gameIcon(String type) {
        if (type.contains("动作")) return "⚔️";
        if (type.contains("角色")) return "🛡️";
        if (type.contains("休闲")) return "🎮";
        if (type.contains("竞速")) return "🏎️";
        if (type.contains("冒险")) return "🚀";
        return "🎮";
    }

    void render() {
        if (list == null) return;

        list.removeAllViews();

        if (loading) {
            status.setText(
                refreshingByGesture ? "正在刷新..." : "正在加载..."
            );
            return;
                }
        String key = search.getText().toString()
            .trim().toLowerCase();

        int count = 0;

        for (int i = 0; i < games.size(); i++) {
            Game game = games.get(i);

            if (!category.equals("全部") &&
                !category.equals(game.type)) continue;

            if (!game.name.toLowerCase().contains(key)) continue;

            count++;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(0);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(15, 18, 15, 18);
            card.setBackground(shape(0xFF302546));

            LinearLayout.LayoutParams cp =
                new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = 12;
            list.addView(card, cp);

            FrameLayout cover = createCover(
                gameIcon(game.type),
                game.coverUrl,
                dp(48),
                dp(48)
            );

            card.addView(cover);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(1);
            info.setPadding(15, 0, 0, 0);

            card.addView(info,
                new LinearLayout.LayoutParams(0, -2, 1));

            TextView name = label(game.name, 17, Color.WHITE);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);

            TextView type = label(game.type, 13, 0xFFB9AED5);

            LinearLayout.LayoutParams tp =
                new LinearLayout.LayoutParams(-1, -2);
            tp.topMargin = 5;
            info.addView(type, tp);

            TextView price = label(
                formatGamePrice(game.priceCents),
                14,
                game.priceCents > 0 ? 0xFFFFD36A : 0xFF70DDA3
            );

            LinearLayout.LayoutParams priceParams =
                new LinearLayout.LayoutParams(-1, -2);
            priceParams.topMargin = 5;
            info.addView(price, priceParams);

            TextView detail = label(
                "查看详情 ›", 13, 0xFFD5A7FF
            );
            card.addView(detail);
            final int gameIndex = i;

            card.setOnClickListener(v -> {
                if (!requireLoginForFeature()) return;
                showDetail(gameIndex);
            });
        }

        if (count == 0) {
            status.setText(
                games.isEmpty()
                ? "后台暂时没有已启用的内容"
                : "没有找到符合条件的内容"
            );
        } else {
            status.setText("已加载 " + count + " 项内容");
        }
    }

    // 查询当前游戏是否已经收藏
    boolean checkFavorite(Game game) throws Exception {
        String userId = userAuth.getUserId();
        String token = userAuth.getValidAccessToken();

        if (userId.isEmpty() || token.isEmpty() || game.id < 0) {
            throw new Exception("请先登录账号");
        }

        String path =
            "/rest/v1/user_favorites?select=game_id" +
            "&user_id=eq." + Uri.encode(userId) +
            "&game_id=eq." + game.id;

        HttpURLConnection conn = null;

        try {
            URL url = new URL(API_BASE + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Accept", "application/json");

            int code = conn.getResponseCode();

            if (code != 200) {
                throw new Exception("查询收藏失败，服务器返回：" + code);
            }

            String response = readResponse(conn.getInputStream());
            JSONArray array = new JSONArray(response);

            return array.length() > 0;

        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // 读取网络响应
    String readResponse(InputStream stream) throws Exception {
        StringBuilder result = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(stream, "UTF-8")
        )) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }

        return result.toString();
    }

    // 刷新收藏按钮状态
    void loadFavoriteState(Game game, TextView button) {
        if (!userAuth.isLoggedIn()) {
            button.setText("☆ 收藏");
            button.setEnabled(true);
            button.setTag(false);
            return;
        }

        button.setEnabled(false);
        button.setText("正在读取收藏状态...");

        new Thread(() -> {
            try {
                boolean saved = checkFavorite(game);

                runOnUiThread(() -> {
                    button.setTag(saved);
                    button.setText(
                        saved ? "★ 已收藏" : "☆ 收藏"
                    );
                    button.setEnabled(true);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    button.setText("☆ 收藏");
                    button.setEnabled(true);
                    Toast.makeText(
                        this,
                        "读取收藏状态失败：" + e.getMessage(),
                        Toast.LENGTH_LONG
                    ).show();
                });
            }
        }).start();
    }

    // 添加或取消收藏
    void toggleFavorite(Game game, TextView button) {
        if (!userAuth.isLoggedIn()) {
            new AlertDialog.Builder(this)
                .setTitle("需要登录")
                .setMessage("登录账号后才能收藏。")
                .setPositiveButton("去登录", (dialog, which) -> {
                    showAuthDialog(false);
                })
                .setNegativeButton("取消", null)
                .show();
            return;
        }

        if (game.id < 0) {
            Toast.makeText(
                this,
                "编号无效，暂时无法收藏",
                Toast.LENGTH_SHORT
            ).show();
            return;
        }

        button.setEnabled(false);
        button.setText("正在保存...");

        new Thread(() -> {
            HttpURLConnection conn = null;

            try {
                boolean alreadySaved = checkFavorite(game);
                String userId = userAuth.getUserId();
                String token = userAuth.getValidAccessToken();

                String path =
                    "/rest/v1/user_favorites" +
                    "?user_id=eq." + Uri.encode(userId) +
                    "&game_id=eq." + game.id;

                URL url = new URL(
                    API_BASE + (alreadySaved
                        ? path
                        : "/rest/v1/user_favorites")
                );

                conn = (HttpURLConnection) url.openConnection();

                conn.setRequestMethod(alreadySaved ? "DELETE" : "POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty(
                    "Authorization", "Bearer " + token
                );
                conn.setRequestProperty("Accept", "application/json");

                if (!alreadySaved) {
                    conn.setDoOutput(true);
                    conn.setRequestProperty(
                        "Content-Type", "application/json"
                    );

                    JSONObject body = new JSONObject();
                    body.put("game_id", game.id);

                    byte[] data = body.toString().getBytes("UTF-8");

                    try (OutputStream out = conn.getOutputStream()) {
                        out.write(data);
                    }
                }

                int code = conn.getResponseCode();

                if (code < 200 || code >= 300) {
                    InputStream error = conn.getErrorStream();
                    String message = error == null
                        ? "" : readResponse(error);

                    throw new Exception(
                        "服务器返回：" + code +
                        (message.isEmpty() ? "" : " " + message)
                    );
                }

                final boolean newState = !alreadySaved;

                runOnUiThread(() -> {
                    button.setTag(newState);
                    button.setText(
                        newState ? "★ 已收藏" : "☆ 收藏"
                    );
                    button.setEnabled(true);

                    Toast.makeText(
                        this,
                        newState ? "已添加到我的收藏" : "已取消收藏",
                        Toast.LENGTH_SHORT
                    ).show();
                });

            } catch (Exception e) {
                String message = e.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "请检查网络或登录状态后重试";
                }
                final String errorMessage = message;

                runOnUiThread(() -> {
                    button.setEnabled(true);
                    button.setText(
                        Boolean.TRUE.equals(button.getTag())
                            ? "★ 已收藏"
                            : "☆ 收藏"
                    );

                    Toast.makeText(
                        this,
                        "收藏操作失败：" + errorMessage,
                        Toast.LENGTH_LONG
                    ).show();
                });

            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }
    
        // 检查当前用户是否已经购买该游戏
    void checkGamePurchaseStatus(Game game) {
        new Thread(() -> {
            boolean purchased = false;
            String error = "";

            try {
                String token = userAuth.getValidAccessToken();

                URL url = new URL(API_BASE + "/pay/purchases");
                HttpURLConnection conn =
                    (HttpURLConnection) url.openConnection();

                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty(
                    "Authorization", "Bearer " + token
                );

                int code = conn.getResponseCode();

                if (code == 200) {
                    BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                            conn.getInputStream(), "UTF-8"
                        )
                    );

                    StringBuilder result = new StringBuilder();
                    String line;

                    while ((line = reader.readLine()) != null) {
                        result.append(line);
                    }

                    reader.close();

                    JSONArray array =
                        new JSONArray(result.toString());

                    for (int i = 0; i < array.length(); i++) {
                        JSONObject item = array.getJSONObject(i);

                        if (item.optLong("game_id", -1) == game.id) {
                            purchased = true;
                            break;
                        }
                    }
                } else {
                    error = "购买状态查询失败，请稍后重试";
                }

                conn.disconnect();

            } catch (Exception e) {
                error = "无法查询购买状态，请检查登录和网络";
            }

            final boolean finalPurchased = purchased;
            final String finalError = error;

            runOnUiThread(() -> {
                if (currentDetailGame == null ||
                    currentDetailGame.id != game.id ||
                    gameActionButton == null) {
                    return;
                }

                if (!finalError.isEmpty()) {
    purchaseStatusError = true;
    gameActionButton.setTag(false);
    gameActionButton.setText("重新检查购买状态");
    Toast.makeText(
        this, finalError, Toast.LENGTH_SHORT
    ).show();
    return;
                }

                purchaseStatusError = false;

                gameActionButton.setText(
                    finalPurchased ? "立即下载" : "积分兑换"
                );

                gameActionButton.setTag(finalPurchased);
            });

        }).start();
    }

    // 使用积分兑换付费游戏，不再创建现金购买订单
    void redeemGameWithPoints(Game game) {
        if (gameActionButton != null) {
            gameActionButton.setEnabled(false);
            gameActionButton.setText("正在兑换……");
        }
        new Thread(() -> {
            String error = "";
            String successMessage = "";
            HttpURLConnection conn = null;
            try {
                String token = userAuth.getValidAccessToken();
                URL url = new URL(API_BASE + "/points/redeem");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(20000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("Authorization", "Bearer " + token);
                JSONObject body = new JSONObject();
                body.put("game_id", game.id);
                OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), "UTF-8");
                writer.write(body.toString());
                writer.flush();
                writer.close();

                int code = conn.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                    ? conn.getInputStream() : conn.getErrorStream();
                StringBuilder response = new StringBuilder();
                if (stream != null) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                    reader.close();
                }
                JSONObject data = response.length() == 0
                    ? new JSONObject() : new JSONObject(response.toString());
                if (code == 200 || code == 201) {
                    successMessage = data.optString("message",
                        "积分兑换成功");
                    String remaining = data.optString("remaining_points", "");
                    if (!remaining.isEmpty()) successMessage += "\n剩余积分：" + remaining;
                } else {
                    error = data.optString("message",
                        data.optString("error", "兑换失败，请稍后重试（HTTP " + code + "）"));
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? "兑换请求失败，请检查网络后重试" : e.getMessage();
            } finally {
                if (conn != null) conn.disconnect();
            }

            final String finalError = error;
            final String finalSuccess = successMessage;
            runOnUiThread(() -> {
                if (gameActionButton != null && currentDetailGame != null
                    && currentDetailGame.id == game.id) {
                    gameActionButton.setEnabled(true);
                    if (finalError.isEmpty()) {
                        gameActionButton.setText("立即下载");
                        gameActionButton.setTag(true);
                        purchaseStatusError = false;
                    } else {
                        gameActionButton.setText("积分兑换");
                    }
                }
                if (finalError.isEmpty()) {
                    new AlertDialog.Builder(this)
                        .setTitle("兑换成功")
                        .setMessage(finalSuccess)
                        .setPositiveButton("立即下载", (dialog, which) -> downloadGame(game))
                        .setNegativeButton("稍后下载", null)
                        .show();
                } else {
                    new AlertDialog.Builder(this)
                        .setTitle("兑换未成功")
                        .setMessage(finalError)
                        .setNegativeButton("知道了", null)
                        .setPositiveButton("充值积分", (dialog, which) -> {
                            PointsCenterPage.open(
                                this,
                                userAuth,
                                () -> showUserCenter()
                            );
                        })
                        .show();
                }
            });
        }).start();
    }

    // 详情页主按钮：已拥有则下载，否则使用积分兑换
    void handleGameAction(Game game) {
        if (game.priceCents <= 0) {
            downloadGame(game);
            return;
        }
        if (userAuth.getUserId().isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("需要登录")
                .setMessage("请先注册登录再使用积分兑换。")
                .setPositiveButton("知道了", null)
                .show();
            return;
        }
        if (purchaseStatusError) {
            if (gameActionButton != null) gameActionButton.setText("正在重新检查……");
            checkGamePurchaseStatus(game);
            return;
        }
        if (gameActionButton != null && Boolean.TRUE.equals(gameActionButton.getTag())) {
            downloadGame(game);
            return;
        }
        String pointsCost = (game.priceCents / 100) + "."
            + String.format(java.util.Locale.US, "%02d", game.priceCents % 100);
        // 先从服务器读取后台当前设置，避免客户端写死兑换有效期
        if (gameActionButton != null) {
            gameActionButton.setEnabled(false);
            gameActionButton.setText("正在读取兑换规则……");
        }

        new Thread(() -> {
            String validityText = "兑换授权有效期以服务器实际设置为准。";
            HttpURLConnection conn = null;
            try {
                URL url = new URL(API_BASE + "/rest/v1/points-redemption-validity");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/json");

                int code = conn.getResponseCode();
                if (code == 200) {
                    StringBuilder response = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            response.append(line);
                        }
                    }

                    JSONObject config = new JSONObject(response.toString());
                    int days = config.optInt("valid_days", -1);
                    if (days == 0 || config.optBoolean("permanent", false)) {
                        validityText = "兑换后授权永久有效。";
                    } else if (days > 0) {
                        validityText = "兑换后授权有效期为" + days + "天。";
                    }
                }
            } catch (Exception ignored) {
                // 查询失败时使用中性文案，不错误显示固定天数
            } finally {
                if (conn != null) conn.disconnect();
            }

            final String finalValidityText = validityText;
            runOnUiThread(() -> {
                if (gameActionButton != null && currentDetailGame != null
                        && currentDetailGame.id == game.id) {
                    gameActionButton.setEnabled(true);
                    gameActionButton.setText("积分兑换");
                }

                if (currentDetailGame == null || currentDetailGame.id != game.id) {
                    return;
                }

                new AlertDialog.Builder(this)
                    .setTitle("积分兑换")
                    .setMessage("确定使用 " + pointsCost + " 积分兑换《" + game.name
                        + "》吗？" + finalValidityText)
                    .setPositiveButton("确认兑换", (dialog, which) -> redeemGameWithPoints(game))
                    .setNegativeButton("取消", null)
                    .show();
            });
        }).start();
    }

    // 打开游戏下载地址
    void downloadGame(Game game) {
        if (game.downloadUrl == null ||
            game.downloadUrl.isEmpty()) {
            Toast.makeText(
                this, "暂未提供下载", Toast.LENGTH_SHORT
            ).show();
            return;
        }

        try {
            Intent intent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse(game.downloadUrl)
            );
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(
                this, "无法打开下载链接", Toast.LENGTH_SHORT
            ).show();
        }
    }

        @Override
    protected void onResume() {
        super.onResume();
        supportBadgeHandler.removeCallbacks(supportBadgePoll);
        supportBadgeHandler.post(supportBadgePoll);

        if (waitingForPaymentReturn) {
            waitingForPaymentReturn = false;

            if (currentDetailGame != null &&
                currentDetailGame.priceCents > 0) {
                checkGamePurchaseStatus(currentDetailGame);
            }
        }
    }

    @Override
    protected void onPause() {
        supportBadgeHandler.removeCallbacks(supportBadgePoll);
        super.onPause();
    }


    void showDetail(int index) {
    Game game = games.get(index);

    // 详情页面整体容器
    LinearLayout detailContainer = new LinearLayout(this);
    detailContainer.setOrientation(1);
    detailContainer.setBackgroundColor(purple);

    // 可滚动的游戏详情内容
    ScrollView scroll = new ScrollView(this);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(1);
    root.setPadding(24, 30, 24, 30);
    root.setBackgroundColor(purple);

    scroll.addView(root);

    TextView back = label(
        "‹ 返回列表", 16, 0xFFD5A7FF
    );
    root.addView(back);

    back.setOnClickListener(v -> home());

    FrameLayout cover = createCover(
        gameIcon(game.type),
        game.coverUrl,
        -1,
        dp(210)
    );

    LinearLayout.LayoutParams coverParams =
        new LinearLayout.LayoutParams(-1, dp(210));
    coverParams.topMargin = 20;
    coverParams.bottomMargin = 18;
    root.addView(cover, coverParams);

    TextView title = label(game.name, 26, Color.WHITE);
    title.setTypeface(null, Typeface.BOLD);
    title.setGravity(Gravity.CENTER);
    root.addView(title);

    TextView type = label(game.type, 15, 0xFFB9AED5);
    type.setGravity(Gravity.CENTER);
    root.addView(type);

    TextView price = label(
        formatGamePrice(game.priceCents),
        18,
        game.priceCents > 0
            ? 0xFFFFD36A
            : 0xFF70DDA3
    );
    price.setGravity(Gravity.CENTER);
    root.addView(price);

    String description = game.description;

    if (description.isEmpty()) {
        description = "暂无介绍";
    }

    String extra = "\n\n版本：" +
        (game.version.isEmpty() ? "未填写" : game.version);

    if (!game.fileSize.isEmpty()) {
        extra += "\n文件大小：" + game.fileSize;
    }

    TextView desc = label(
        description + extra,
        16,
        Color.WHITE
    );

    LinearLayout.LayoutParams descParams =
        new LinearLayout.LayoutParams(-1, -2);
    descParams.topMargin = 30;
    root.addView(desc, descParams);

    // 收藏按钮
    TextView favorite = label(
        "☆ 收藏", 17, Color.WHITE
    );
    favorite.setGravity(Gravity.CENTER);
    favorite.setPadding(20, 16, 20, 16);
    favorite.setBackground(shape(0xFF49346C));
    favorite.setTag(false);

    LinearLayout.LayoutParams favoriteParams =
        new LinearLayout.LayoutParams(-1, -2);
    favoriteParams.topMargin = 30;
    root.addView(favorite, favoriteParams);

    favorite.setOnClickListener(v -> {
        toggleFavorite(game, favorite);
    });

    loadFavoriteState(game, favorite);

    // 保留当前游戏及购买状态检查
    currentDetailGame = game;
    purchaseStatusError = false;

    // 购买 / 下载按钮
    gameActionButton = label(
        game.priceCents <= 0
            ? "立即下载"
            : "正在检查授权状态...",
        18,
        Color.WHITE
    );

    gameActionButton.setGravity(Gravity.CENTER);
    gameActionButton.setPadding(20, 16, 20, 16);
    gameActionButton.setBackground(shape(0xFF7545B5));

    gameActionButton.setOnClickListener(v -> {
        handleGameAction(game);
    });

    // 详情内容占据剩余空间，可以上下滚动
    detailContainer.addView(
        scroll,
        new LinearLayout.LayoutParams(
            -1,
            0,
            1
        )
    );

    // 固定在底部导航上方的操作栏
    LinearLayout actionBar = new LinearLayout(this);
    actionBar.setOrientation(1);
    actionBar.setPadding(
        dp(16),
        dp(10),
        dp(16),
        dp(10)
    );
    actionBar.setBackgroundColor(0xFF211A32);

    actionBar.addView(
        gameActionButton,
        new LinearLayout.LayoutParams(-1, -2)
    );

    detailContainer.addView(
        actionBar,
        new LinearLayout.LayoutParams(-1, -2)
    );

    // 保留付费游戏购买状态检查
    if (game.priceCents > 0) {
        checkGamePurchaseStatus(game);
    }

    // 保留原来的底部导航
    showPageWithBottomNav(detailContainer, 0);
}

    @Override
protected void onActivityResult(
        int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == 7301 &&
            resultCode == RESULT_OK &&
            data != null &&
            data.getData() != null) {
        ReferralCenterPage.onQrPicked(this, data.getData());
        return;
    }

    if (requestCode == 7142 &&
            resultCode == RESULT_OK &&
            data != null &&
            data.getData() != null) {
        CustomerServicePage.onImagePicked(this, data.getData());
    }
}
                }
