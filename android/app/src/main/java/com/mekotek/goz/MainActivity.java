package com.mekotek.goz;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Main dashboard, dataset management, history and reports. */
public class MainActivity extends Activity {
    private static final int REQ_MACHINE_PHOTO = 101;
    private static final int REQ_PART_PHOTO = 102;
    private static final int REQ_MACHINE_SAMPLE = 103;
    private static final int REQ_PART_SAMPLE = 104;
    private static final int REQ_EXPORT_ZIP = 201;
    private static final int REQ_IMPORT_ZIP = 202;
    private static final int REQ_EXPORT_CSV = 203;

    private Db db;
    private FrameLayout content;
    private LinearLayout topBar;
    private LinearLayout bottomNav;
    private String current = "dashboard";
    private long currentId;
    private long parentMachineId;
    private Models.Machine pendingMachine;
    private Models.Part pendingPart;
    private String pendingPhoto;
    private long pendingEntityId;
    private boolean openDatasetAfterStart;
    private boolean resumedOnce;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = Db.getInstance(this);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        Ui.applySystemInsets(root);

        topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Ui.CHARCOAL_DARK);
        topBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 68)));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        bottomNav = Ui.row(this);
        bottomNav.setBackgroundColor(Ui.WHITE);
        bottomNav.setPadding(Ui.dp(this, 6), Ui.dp(this, 5), Ui.dp(this, 6), Ui.dp(this, 6));
        if (android.os.Build.VERSION.SDK_INT >= 21) bottomNav.setElevation(Ui.dp(this, 8));
        root.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);

        if (!handleOpenIntent(getIntent())) showDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!resumedOnce) {
            resumedOnce = true;
            return;
        }
        if (content != null && content.getChildCount() > 0) refreshCurrent();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenIntent(intent);
    }

    private boolean handleOpenIntent(Intent intent) {
        if (intent == null) return false;
        if (intent.getBooleanExtra("open_dataset", false)) {
            showDataset();
            return true;
        }
        String type = intent.getStringExtra("open_type");
        long id = intent.getLongExtra("open_id", 0);
        if (Models.TYPE_MACHINE.equals(type) && id > 0) {
            showMachine(id);
            return true;
        }
        if (Models.TYPE_PART.equals(type) && id > 0) {
            showPart(id);
            return true;
        }
        return false;
    }

    private ScrollView scrollContent() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        return scroll;
    }

    private LinearLayout page(ScrollView scroll) {
        LinearLayout page = Ui.column(this);
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 26));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void setContent(View view, boolean showNav) {
        content.removeAllViews();
        content.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bottomNav.setVisibility(showNav ? View.VISIBLE : View.GONE);
        Ui.animateIn(view, 0);
    }

    private void setHeader(String title, String subtitle, boolean home) {
        topBar.removeAllViews();
        if (home) {
            topBar.addView(Ui.logo(this, false, 38), new LinearLayout.LayoutParams(
                    Ui.dp(this, 48), Ui.dp(this, 44)));
        } else {
            topBar.addView(Ui.iconButton(this, IconView.BACK, Ui.WHITE, new View.OnClickListener() {
                @Override public void onClick(View v) { onBackPressed(); }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
        LinearLayout texts = Ui.column(this);
        TextView t = Ui.text(this, title, home ? 19 : 17, Ui.WHITE, true);
        texts.addView(t);
        if (subtitle != null && subtitle.length() > 0) {
            TextView s = Ui.text(this, subtitle, 11, 0xffbfc2c7, false);
            Ui.margins(s, 0, 2, 0, 0);
            texts.addView(s);
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 10);
        topBar.addView(texts, tp);
        if (home) {
            topBar.addView(Ui.iconButton(this, IconView.GEAR, Ui.GOLD, new View.OnClickListener() {
                @Override public void onClick(View v) { showSettings(); }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
    }

    private void buildBottomNav(String active) {
        bottomNav.removeAllViews();
        addNavItem("dashboard", "Panel", IconView.HOME, active);
        addNavItem("machines", "Makineler", IconView.MACHINE, active);
        addNavItem("scan", "Tanı", IconView.SCAN, active);
        addNavItem("checks", "Kontrol", IconView.CHECK, active);
        addNavItem("history", "Geçmiş", IconView.HISTORY, active);
    }

    private void addNavItem(final String key, String label, int icon, String active) {
        boolean selected = key.equals(active);
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 4));
        int color = selected ? Ui.GOLD : 0xff8b9097;
        IconView iv = new IconView(this).icon(icon).tint(color).animated(selected);
        item.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView text = Ui.text(this, label, 10, color, selected);
        Ui.margins(text, 0, 3, 0, 0);
        item.addView(text);
        item.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if ("dashboard".equals(key)) showDashboard();
                else if ("machines".equals(key)) showMachines();
                else if ("scan".equals(key)) startActivity(new Intent(MainActivity.this, RecognitionActivity.class));
                else if ("checks".equals(key)) showChecks();
                else if ("history".equals(key)) showHistory();
            }
        });
        bottomNav.addView(item, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    // ------------------------------------------------------------------ dashboard

    private void showDashboard() {
        current = "dashboard";
        setHeader("MEKOTEK GÖZ", "Görsel varlık ve üretim takip", true);
        buildBottomNav("dashboard");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        Models.Stats stats = db.stats();

        LinearLayout hero = Ui.column(this);
        hero.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20));
        hero.setBackground(Ui.gradient(this, 0xff3b3b3b, 0xff202326, 24));
        LinearLayout heroTop = Ui.row(this);
        ImageView mark = Ui.logo(this, false, 48);
        heroTop.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 58), Ui.dp(this, 54)));
        LinearLayout heroBrand = Ui.column(this);
        heroBrand.addView(Ui.text(this, "MEKOTEK GÖZ", 19, Ui.WHITE, true));
        TextView heroSub = Ui.text(this, "Gördüğünü anla · Üretimi takip et", 12, Ui.GOLD_LIGHT, false);
        Ui.margins(heroSub, 0, 3, 0, 0);
        heroBrand.addView(heroSub);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        brandParams.leftMargin = Ui.dp(this, 10);
        heroTop.addView(heroBrand, brandParams);
        hero.addView(heroTop);
        TextView heroTitle = Ui.text(this, "Kamerayı okut.\nMakineyi ve parçasını tanı.", 25, Ui.WHITE, true);
        Ui.margins(heroTitle, 0, 20, 0, 0);
        hero.addView(heroTitle);
        TextView heroText = Ui.text(this, "Kendi fotoğraflarınla veri seti oluştur; uygulama çevrimdışı eşleştirsin ve hangi makinede kullanıldığını göstersin.",
                13, 0xffd0d2d6, false);
        Ui.margins(heroText, 0, 10, 0, 18);
        hero.addView(heroText);
        LinearLayout heroButtons = Ui.row(this);
        View scan = Ui.button(this, "Canlı tanıma", IconView.SCAN, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(MainActivity.this, RecognitionActivity.class));
                    }
                });
        heroButtons.addView(scan, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View dataset = Ui.button(this, "Veri seti", IconView.DATASET, 0xff4a4c50, Ui.WHITE,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showDataset(); }
                });
        LinearLayout.LayoutParams dataParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        dataParams.leftMargin = Ui.dp(this, 10);
        heroButtons.addView(dataset, dataParams);
        hero.addView(heroButtons);
        page.addView(hero);

        LinearLayout stats1 = Ui.row(this);
        View stat1 = Ui.statCard(this, IconView.MACHINE, Ui.GOLD, stats.machines, "Makine");
        View stat2 = Ui.statCard(this, IconView.GEAR, Ui.TEAL, stats.parts, "Parça");
        stats1.addView(stat1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams stat2p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        stat2p.leftMargin = Ui.dp(this, 10);
        stats1.addView(stat2, stat2p);
        Ui.margins(stats1, 0, 14, 0, 0);
        page.addView(stats1);
        LinearLayout stats2 = Ui.row(this);
        View stat3 = Ui.statCard(this, IconView.IMAGE, Ui.BLUE, stats.samples, "Eğitim fotoğrafı");
        View stat4 = Ui.statCard(this, IconView.CHECK, Ui.ORANGE, stats.checks, "Üretim kontrolü");
        stats2.addView(stat3, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams stat4p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        stat4p.leftMargin = Ui.dp(this, 10);
        stats2.addView(stat4, stat4p);
        Ui.margins(stats2, 10, 0, 0, 0);
        page.addView(stats2);

        TextView quickTitle = Ui.title(this, "Hızlı işlemler");
        quickTitle.setTextSize(18);
        Ui.margins(quickTitle, 0, 22, 0, 10);
        page.addView(quickTitle);
        LinearLayout quick = Ui.row(this);
        quick.addView(quickAction("Makine ekle", IconView.MACHINE, Ui.GOLD, new View.OnClickListener() {
            @Override public void onClick(View v) { showMachineForm(new Models.Machine(), null); }
        }), quickParams(0));
        quick.addView(quickAction("Parça ekle", IconView.GEAR, Ui.TEAL, new View.OnClickListener() {
            @Override public void onClick(View v) { startNewPart(0); }
        }), quickParams(8));
        quick.addView(quickAction("Fotoğraflar", IconView.IMAGE, Ui.BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showDataset(); }
        }), quickParams(8));
        quick.addView(quickAction("Rapor", IconView.CHART, Ui.ORANGE, new View.OnClickListener() {
            @Override public void onClick(View v) { showHistory(); }
        }), quickParams(8));
        page.addView(quick);

        LinearLayout recentHeader = Ui.row(this);
        TextView recentTitle = Ui.title(this, "Son tanımalar");
        recentTitle.setTextSize(18);
        recentHeader.addView(recentTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (stats.recognitions > 0) {
            TextView all = Ui.text(this, "Tümü", 13, Ui.GOLD, true);
            all.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            all.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showHistory(); }
            });
            recentHeader.addView(all);
        }
        Ui.margins(recentHeader, 0, 22, 0, 10);
        page.addView(recentHeader);
        List<Models.Recognition> recent = db.listRecognitions(4);
        if (recent.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            TextView t = Ui.text(this, "Henüz tanıma yapılmadı. Veri setinizi oluşturduktan sonra " +
                    "kamerayı bir makineye veya parçaya doğrultun.", 13, Ui.MUTED, false);
            empty.addView(t);
            page.addView(empty);
        } else {
            for (Models.Recognition r : recent) {
                View row = recognitionRow(r);
                Ui.margins(row, 0, 0, 0, 10);
                page.addView(row);
            }
        }

        LinearLayout checksCard = Ui.card(this);
        checksCard.setBackground(Ui.gradient(this, 0xff0c7f74, 0xff08554e, 20));
        LinearLayout checksRow = Ui.row(this);
        IconView checkIcon = new IconView(this).icon(IconView.CHECK).tint(Ui.WHITE).animated(true);
        checksRow.addView(checkIcon, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        LinearLayout checkTexts = Ui.column(this);
        checkTexts.addView(Ui.text(this, "Üretim kontrolleri", 16, Ui.WHITE, true));
        TextView checkSub = Ui.text(this, stats.checks + " kayıt · ürün/seri no ve kontrol sonucu",
                12, 0xffd4f2ec, false);
        Ui.margins(checkSub, 0, 3, 0, 0);
        checkTexts.addView(checkSub);
        LinearLayout.LayoutParams checkTextParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        checkTextParams.leftMargin = Ui.dp(this, 12);
        checksRow.addView(checkTexts, checkTextParams);
        checksRow.addView(new IconView(this).icon(IconView.CHEVRON).tint(Ui.WHITE),
                new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 24)));
        checksCard.addView(checksRow);
        checksCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showChecks(); }
        });
        Ui.press(checksCard);
        Ui.margins(checksCard, 0, 20, 0, 0);
        page.addView(checksCard);

        LinearLayout guide = Ui.card(this);
        guide.setBackground(Ui.rounded(this, 0xfffff8ec, 20, 0x33d89a38, 1));
        guide.addView(Ui.text(this, "Profesyonel veri seti ipuçları", 16, Ui.CHARCOAL, true));
        addGuideStep(guide, "1", "Önce makinenin genel fotoğrafını çekin ve adını tanımlayın.");
        addGuideStep(guide, "2", "Her parça için 3–5 farklı açı ve ışıkta fotoğraf ekleyin.");
        addGuideStep(guide, "3", "Tanıma sırasında parçayı çerçeveye yakın ve net yerleştirin.");
        Ui.margins(guide, 0, 20, 0, 0);
        page.addView(guide);

        setContent(scroll, true);
    }

    private LinearLayout.LayoutParams quickParams(int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.leftMargin = Ui.dp(this, leftMargin);
        return p;
    }

    private View quickAction(String label, int icon, int color, View.OnClickListener listener) {
        LinearLayout box = Ui.column(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12));
        box.setBackground(Ui.rounded(this, Ui.WHITE, 16, Ui.LINE, 1));
        IconView iv = new IconView(this).icon(icon).tint(color).animated(true);
        box.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
        TextView text = Ui.text(this, label, 11, Ui.INK, true);
        text.setGravity(Gravity.CENTER);
        Ui.margins(text, 0, 7, 0, 0);
        box.addView(text);
        box.setOnClickListener(listener);
        Ui.press(box);
        return box;
    }

    private void addGuideStep(LinearLayout parent, String number, String text) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.TOP);
        TextView n = Ui.text(this, number, 12, Ui.WHITE, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.rounded(this, Ui.GOLD, 20, 0, 0));
        row.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 25), Ui.dp(this, 25)));
        TextView t = Ui.text(this, text, 13, Ui.CHARCOAL, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 10);
        tp.topMargin = Ui.dp(this, 2);
        row.addView(t, tp);
        Ui.margins(row, 0, 12, 0, 0);
        parent.addView(row);
    }

    // ------------------------------------------------------------------ machines

    private void showMachines() {
        current = "machines";
        setHeader("Makineler", "Tanımlı üretim varlıkları", false);
        buildBottomNav("machines");
        ScrollView scroll = scrollContent();
        final LinearLayout page = page(scroll);
        LinearLayout top = Ui.row(this);
        TextView title = Ui.title(this, "Makine veri seti");
        title.setTextSize(20);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View add = Ui.button(this, "Yeni makine", IconView.PLUS, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showMachineForm(new Models.Machine(), null); }
                });
        top.addView(add);
        page.addView(top);
        final EditText search = Ui.input(this, "Makine adı, kodu veya konum ara", false);
        Ui.margins(search, 0, 14, 0, 12);
        page.addView(search);
        final LinearLayout list = Ui.column(this);
        page.addView(list);
        fillMachineList(list, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                fillMachineList(list, s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        setContent(scroll, true);
    }

    private void fillMachineList(LinearLayout list, String query) {
        list.removeAllViews();
        List<Models.Machine> machines = db.listMachines(query);
        if (machines.isEmpty()) {
            list.addView(Ui.empty(this, IconView.MACHINE,
                    query.length() > 0 ? "Sonuç bulunamadı" : "Henüz makine yok",
                    query.length() > 0 ? "Farklı bir ad veya kod deneyin." :
                            "İlk makinenin fotoğrafını çekerek veri setinizi oluşturun.",
                    query.length() > 0 ? null : "İlk makineyi ekle",
                    query.length() > 0 ? null : new View.OnClickListener() {
                        @Override public void onClick(View v) { showMachineForm(new Models.Machine(), null); }
                    }));
            return;
        }
        for (Models.Machine machine : machines) {
            View row = machineRow(machine);
            Ui.margins(row, 0, 0, 0, 10);
            list.addView(row);
        }
    }

    private View machineRow(final Models.Machine machine) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        card.setBackground(Ui.rounded(this, Ui.WHITE, 18, Ui.LINE, 1));
        card.addView(imageBox(machine.coverPath, 72, 72, IconView.MACHINE, Ui.GOLD));
        LinearLayout texts = Ui.column(this);
        TextView name = Ui.text(this, machine.name, 16, Ui.INK, true);
        texts.addView(name);
        String meta = (machine.code.length() > 0 ? machine.code + " · " : "") +
                (machine.location.length() > 0 ? machine.location : "Konum belirtilmedi");
        TextView sub = Ui.text(this, meta, 12, Ui.MUTED, false);
        Ui.margins(sub, 0, 4, 0, 0);
        texts.addView(sub);
        TextView counts = Ui.text(this, machine.partCount + " parça · " + machine.sampleCount +
                " eğitim fotoğrafı", 11, Ui.TEAL, true);
        Ui.margins(counts, 0, 7, 0, 0);
        texts.addView(counts);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 12);
        card.addView(texts, tp);
        IconView chevron = new IconView(this).icon(IconView.CHEVRON).tint(0xffb0b4bb);
        card.addView(chevron, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 24)));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMachine(machine.id); }
        });
        Ui.press(card);
        return card;
    }

    private View imageBox(String path, int widthDp, int heightDp, int icon, int color) {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.rounded(this, 0xfff0f1f4, 15, 0, 0));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (path != null && path.length() > 0) {
            ImageTools.loadInto(image, path);
        } else {
            IconView placeholder = new IconView(this).icon(icon).tint(color);
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.CENTER);
            box.addView(placeholder, pp);
        }
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, widthDp), Ui.dp(this, heightDp)));
        return box;
    }

    private void showMachine(long id) {
        final Models.Machine machine = db.getMachine(id);
        if (machine == null) {
            showMachines();
            return;
        }
        current = "machine";
        currentId = id;
        setHeader("Makine detayı", machine.code.length() > 0 ? machine.code : "MEKOTEK GÖZ", false);
        buildBottomNav("machines");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        FrameLayout cover = (FrameLayout) imageBox(machine.coverPath, 360, 190, IconView.MACHINE, Ui.GOLD);
        page.addView(cover, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 190)));
        TextView name = Ui.title(this, machine.name);
        Ui.margins(name, 0, 16, 0, 0);
        page.addView(name);
        LinearLayout meta = Ui.row(this);
        if (machine.code.length() > 0) meta.addView(Ui.chip(this, machine.code, Ui.GOLD));
        if (machine.location.length() > 0) {
            TextView location = Ui.chip(this, machine.location, Ui.BLUE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(this, 8);
            meta.addView(location, lp);
        }
        Ui.margins(meta, 0, 8, 0, 0);
        page.addView(meta);

        LinearLayout actions = Ui.row(this);
        View addPart = Ui.button(this, "Parça ekle", IconView.PLUS, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { startNewPart(machine.id); }
                });
        actions.addView(addPart, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View addPhoto = Ui.outlineButton(this, "Fotoğraf ekle", IconView.CAMERA, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { launchSampleCamera(Models.TYPE_MACHINE, machine.id); }
                });
        LinearLayout.LayoutParams photoP = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        photoP.leftMargin = Ui.dp(this, 8);
        actions.addView(addPhoto, photoP);
        actions.addView(Ui.iconButton(this, IconView.EDIT, Ui.CHARCOAL, new View.OnClickListener() {
            @Override public void onClick(View v) { showMachineForm(machine, null); }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        actions.addView(Ui.iconButton(this, IconView.DELETE, Ui.RED, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(MainActivity.this, "Makine silinsin mi?",
                        "Makine, parçaları ve tüm eğitim fotoğrafları silinecek. Bu işlem geri alınamaz.",
                        "Sil", new Runnable() {
                            @Override public void run() {
                                db.deleteMachine(machine.id);
                                Ui.toast(MainActivity.this, "Makine silindi");
                                showMachines();
                            }
                        });
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        Ui.margins(actions, 0, 16, 0, 0);
        page.addView(actions);

        if (machine.sampleCount < 3) {
            LinearLayout tip = Ui.card(this);
            tip.setBackground(Ui.rounded(this, 0xfffff7e8, 16, 0x44d89a38, 1));
            tip.addView(Ui.text(this, "Tanıma kalitesini artırın", 14, Ui.CHARCOAL, true));
            TextView t = Ui.text(this, "Bu makine için farklı açılardan en az 3 fotoğraf önerilir. " +
                    "Ardından alt kısımdan parçalarını tanımlayın.", 12, Ui.MUTED, false);
            Ui.margins(t, 0, 5, 0, 0);
            tip.addView(t);
            Ui.margins(tip, 0, 14, 0, 0);
            page.addView(tip);
        }

        if (machine.description.length() > 0 || machine.notes.length() > 0) {
            LinearLayout info = Ui.card(this);
            Ui.infoRow(this, info, IconView.INFO, Ui.BLUE, "Açıklama", machine.description);
            Ui.infoRow(this, info, IconView.EDIT, Ui.GOLD, "Notlar", machine.notes);
            Ui.margins(info, 0, 14, 0, 0);
            page.addView(info);
        }

        LinearLayout partsHeader = Ui.row(this);
        TextView partsTitle = Ui.title(this, "Parçalar");
        partsTitle.setTextSize(18);
        partsHeader.addView(partsTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView partCount = Ui.text(this, machine.partCount + " kayıt", 12, Ui.MUTED, false);
        partsHeader.addView(partCount);
        Ui.margins(partsHeader, 0, 20, 0, 10);
        page.addView(partsHeader);
        List<Models.Part> parts = db.listParts(id);
        if (parts.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.text(this, "Bu makineye ait parça tanımlanmadı. " +
                    "Parçanın fotoğrafını çekip adını ve kullanıldığı yeri girin.", 13, Ui.MUTED, false));
            View add = Ui.outlineButton(this, "İlk parçayı ekle", IconView.PLUS, Ui.TEAL,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { startNewPart(machine.id); }
                    });
            Ui.margins(add, 0, 12, 0, 0);
            empty.addView(add);
            page.addView(empty);
        } else {
            for (Models.Part part : parts) {
                View row = partRow(part);
                Ui.margins(row, 0, 0, 0, 10);
                page.addView(row);
            }
        }

        LinearLayout samplesHeader = Ui.row(this);
        TextView samplesTitle = Ui.title(this, "Makine eğitim fotoğrafları");
        samplesTitle.setTextSize(17);
        samplesHeader.addView(samplesTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Ui.margins(samplesHeader, 0, 20, 0, 10);
        page.addView(samplesHeader);
        addSampleStrip(page, Models.TYPE_MACHINE, id);
        setContent(scroll, true);
    }

    private void startNewPart(long machineId) {
        List<Models.Machine> machines = db.listMachines(null);
        if (machines.isEmpty()) {
            Ui.toast(this, "Önce bir makine tanımlayın");
            showMachineForm(new Models.Machine(), null);
            return;
        }
        Models.Part part = new Models.Part();
        part.machineId = machineId > 0 ? machineId : machines.get(0).id;
        showPartForm(part, null);
    }

    private View partRow(final Models.Part part) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        card.setBackground(Ui.rounded(this, Ui.WHITE, 18, Ui.LINE, 1));
        card.addView(imageBox(part.coverPath, 64, 64, IconView.GEAR, Ui.TEAL));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, part.name, 15, Ui.INK, true));
        TextView sub = Ui.text(this, (part.code.length() > 0 ? part.code + " · " : "") +
                (part.usageInfo.length() > 0 ? part.usageInfo : "Kullanım bilgisi yok"), 12, Ui.MUTED, false);
        sub.setMaxLines(2);
        Ui.margins(sub, 0, 4, 0, 0);
        texts.addView(sub);
        TextView count = Ui.text(this, part.sampleCount + " eğitim fotoğrafı", 11, Ui.TEAL, true);
        Ui.margins(count, 0, 6, 0, 0);
        texts.addView(count);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 12);
        card.addView(texts, tp);
        TextView critical = Ui.chip(this, part.criticality, Ui.criticalityColor(part.criticality));
        card.addView(critical);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPart(part.id); }
        });
        Ui.press(card);
        return card;
    }

    private void addSampleStrip(LinearLayout page, String type, long entityId) {
        List<Models.Sample> samples = db.listSamples(type, entityId);
        if (samples.isEmpty()) {
            TextView empty = Ui.text(this, "Henüz eğitim fotoğrafı yok.", 13, Ui.MUTED, false);
            page.addView(empty);
            return;
        }
        android.widget.HorizontalScrollView horizontal = new android.widget.HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = Ui.row(this);
        for (final Models.Sample sample : samples) {
            FrameLayout item = new FrameLayout(this);
            item.setBackground(Ui.rounded(this, Ui.WHITE, 15, Ui.LINE, 1));
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ImageTools.loadInto(image, sample.imagePath);
            item.addView(image, new FrameLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104)));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showImageDialog(sample.imagePath, "Eğitim fotoğrafı"); }
            });
            item.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    Ui.confirm(MainActivity.this, "Fotoğraf silinsin mi?",
                            "Bu eğitim fotoğrafı veri setinden kaldırılacak.", "Sil", new Runnable() {
                                @Override public void run() {
                                    db.deleteSample(sample.id);
                                    refreshCurrent();
                                }
                            });
                    return true;
                }
            });
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104));
            ip.rightMargin = Ui.dp(this, 10);
            strip.addView(item, ip);
        }
        horizontal.addView(strip);
        page.addView(horizontal);
        TextView hint = Ui.text(this, "Fotoğrafa dokunun büyütmek, basılı tutun silmek için.", 11, Ui.MUTED, false);
        Ui.margins(hint, 0, 8, 0, 0);
        page.addView(hint);
    }

    private void showImageDialog(String path, String title) {
        final AlertDialog dialog = new AlertDialog.Builder(this).create();
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        box.addView(Ui.text(this, title, 16, Ui.INK, true));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setAdjustViewBounds(true);
        Bitmap bitmap = ImageTools.decodeFile(path, 1400);
        image.setImageBitmap(bitmap);
        Ui.margins(image, 0, 10, 0, 10);
        box.addView(image, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(Ui.button(this, "Kapat", IconView.CLOSE, Ui.CHARCOAL, Ui.WHITE,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                }));
        dialog.setView(box);
        dialog.show();
    }

    private void showPart(long id) {
        final Models.Part part = db.getPart(id);
        if (part == null) {
            showMachines();
            return;
        }
        current = "part";
        currentId = id;
        parentMachineId = part.machineId;
        setHeader("Parça detayı", part.code.length() > 0 ? part.code : "MEKOTEK GÖZ", false);
        buildBottomNav("machines");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        page.addView(imageBox(part.coverPath, 360, 190, IconView.GEAR, Ui.TEAL),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 190)));
        TextView name = Ui.title(this, part.name);
        Ui.margins(name, 0, 16, 0, 0);
        page.addView(name);
        LinearLayout chips = Ui.row(this);
        if (part.code.length() > 0) chips.addView(Ui.chip(this, part.code, Ui.TEAL));
        TextView critical = Ui.chip(this, part.criticality, Ui.criticalityColor(part.criticality));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.leftMargin = Ui.dp(this, 8);
        chips.addView(critical, cp);
        Ui.margins(chips, 0, 8, 0, 0);
        page.addView(chips);

        LinearLayout machineCard = Ui.card(this);
        machineCard.addView(Ui.label(this, "Kullanıldığı makine"));
        TextView machineName = Ui.text(this, part.machineName +
                (part.machineCode.length() > 0 ? " · " + part.machineCode : ""), 17, Ui.INK, true);
        Ui.margins(machineName, 0, 4, 0, 0);
        machineCard.addView(machineName);
        if (part.machineLocation.length() > 0) {
            TextView location = Ui.text(this, part.machineLocation, 12, Ui.MUTED, false);
            Ui.margins(location, 0, 3, 0, 0);
            machineCard.addView(location);
        }
        machineCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMachine(part.machineId); }
        });
        Ui.margins(machineCard, 0, 14, 0, 0);
        page.addView(machineCard);

        LinearLayout actions = Ui.row(this);
        View addPhoto = Ui.button(this, "Fotoğraf ekle", IconView.CAMERA, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { launchSampleCamera(Models.TYPE_PART, part.id); }
                });
        actions.addView(addPhoto, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View edit = Ui.outlineButton(this, "Düzenle", IconView.EDIT, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showPartForm(part, null); }
                });
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        ep.leftMargin = Ui.dp(this, 8);
        actions.addView(edit, ep);
        actions.addView(Ui.iconButton(this, IconView.DELETE, Ui.RED, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirm(MainActivity.this, "Parça silinsin mi?",
                        "Parça ve eğitim fotoğrafları silinecek. Tanıma geçmişi korunur.", "Sil",
                        new Runnable() {
                            @Override public void run() {
                                long machineId = part.machineId;
                                db.deletePart(part.id);
                                Ui.toast(MainActivity.this, "Parça silindi");
                                showMachine(machineId);
                            }
                        });
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        Ui.margins(actions, 0, 14, 0, 0);
        page.addView(actions);

        if (part.sampleCount < 3) {
            LinearLayout tip = Ui.card(this);
            tip.setBackground(Ui.rounded(this, 0xfffff7e8, 16, 0x44d89a38, 1));
            tip.addView(Ui.text(this, "Bu parça için daha fazla örnek önerilir", 14, Ui.CHARCOAL, true));
            TextView t = Ui.text(this, "Parçanın farklı yüzlerini ve montaj konumunu 3–5 fotoğrafla kaydedin. " +
                    "Benzer parçalarda arka planı sade tutun.", 12, Ui.MUTED, false);
            Ui.margins(t, 0, 5, 0, 0);
            tip.addView(t);
            Ui.margins(tip, 0, 14, 0, 0);
            page.addView(tip);
        }

        LinearLayout info = Ui.card(this);
        Ui.infoRow(this, info, IconView.INFO, Ui.BLUE, "Kullanım / Görev", part.usageInfo);
        Ui.infoRow(this, info, IconView.EDIT, Ui.GOLD, "Açıklama", part.description);
        Ui.infoRow(this, info, IconView.GEAR, Ui.TEAL, "Bakım bilgisi", part.maintenanceInfo);
        Ui.margins(info, 0, 14, 0, 0);
        page.addView(info);

        TextView samplesTitle = Ui.title(this, "Parça eğitim fotoğrafları");
        samplesTitle.setTextSize(17);
        Ui.margins(samplesTitle, 0, 20, 0, 10);
        page.addView(samplesTitle);
        addSampleStrip(page, Models.TYPE_PART, id);
        setContent(scroll, true);
    }

    // ------------------------------------------------------------------ forms

    private void showMachineForm(final Models.Machine machine, String photoPath) {
        current = "machine_form";
        currentId = machine.id;
        pendingMachine = machine;
        pendingPhoto = photoPath;
        setHeader(machine.id > 0 ? "Makineyi düzenle" : "Yeni makine", "1. Fotoğraf · 2. Kimlik bilgileri", false);
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        LinearLayout step = Ui.card(this);
        step.setBackground(Ui.rounded(this, 0xfffff8ec, 18, 0x33d89a38, 1));
        step.addView(Ui.text(this, machine.id > 0 ? "Makine fotoğrafını güncelleyin" :
                "Önce makinenin fotoğrafını çekin", 16, Ui.CHARCOAL, true));
        TextView hint = Ui.text(this, "Makinenin genel görünümünü net ve iyi ışıkta çekin. " +
                "Kaydettikten sonra parçalarını aynı makineye bağlayabilirsiniz.", 12, Ui.MUTED, false);
        Ui.margins(hint, 0, 5, 0, 12);
        step.addView(hint);
        final String existing = photoPath != null ? photoPath : machine.coverPath;
        if (existing != null && existing.length() > 0) {
            step.addView(imageBox(existing, 340, 180, IconView.MACHINE, Ui.GOLD),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 180)));
        }
        View photo = Ui.outlineButton(this, existing == null ? "Makine fotoğrafı çek" : "Fotoğrafı yenile",
                IconView.CAMERA, Ui.GOLD, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        collectMachineForm();
                        launchCamera("Makine fotoğrafı", "Makinenin tamamını çerçeveye alın", REQ_MACHINE_PHOTO);
                    }
                });
        Ui.margins(photo, 0, 12, 0, 0);
        step.addView(photo);
        page.addView(step);

        LinearLayout fields = Ui.card(this);
        fields.addView(Ui.label(this, "Makine adı *"));
        final EditText name = Ui.input(this, "Örn. CNC Dik İşlem Merkezi", false);
        name.setText(machine.name);
        Ui.margins(name, 0, 6, 0, 12);
        fields.addView(name);
        fields.addView(Ui.label(this, "Makine kodu / Demirbaş no"));
        final EditText code = Ui.input(this, "Örn. CNC-01", false);
        code.setText(machine.code);
        Ui.margins(code, 0, 6, 0, 12);
        fields.addView(code);
        fields.addView(Ui.label(this, "Konum / Hat"));
        final EditText location = Ui.input(this, "Örn. A Hattı · 2. İstasyon", false);
        location.setText(machine.location);
        Ui.margins(location, 0, 6, 0, 12);
        fields.addView(location);
        fields.addView(Ui.label(this, "Açıklama"));
        final EditText description = Ui.input(this, "Makinenin görevi ve önemli özellikleri", true);
        description.setText(machine.description);
        Ui.margins(description, 0, 6, 0, 12);
        fields.addView(description);
        fields.addView(Ui.label(this, "Notlar"));
        final EditText notes = Ui.input(this, "Bakım, güvenlik veya üretim notları", true);
        notes.setText(machine.notes);
        Ui.margins(notes, 0, 6, 0, 0);
        fields.addView(notes);
        Ui.margins(fields, 0, 14, 0, 0);
        page.addView(fields);
        formName = name;
        formCode = code;
        formLocation = location;
        formDescription = description;
        formNotes = notes;

        LinearLayout actions = Ui.row(this);
        View cancel = Ui.outlineButton(this, "Vazgeç", IconView.CLOSE, Ui.MUTED,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { onBackPressed(); }
                });
        actions.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View save = Ui.button(this, machine.id > 0 ? "Değişiklikleri kaydet" : "Makineyi tanıt",
                IconView.CHECK, Ui.GOLD, Ui.CHARCOAL, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        collectMachineForm();
                        saveMachine(machine);
                    }
                });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        sp.leftMargin = Ui.dp(this, 10);
        actions.addView(save, sp);
        Ui.margins(actions, 0, 18, 0, 0);
        page.addView(actions);
        setContent(scroll, false);
    }

    private EditText formName, formCode, formLocation, formDescription, formNotes;
    private EditText formUsage, formMaintenance;
    private Spinner formMachineSpinner, formCriticality;

    private void collectMachineForm() {
        if (pendingMachine == null) pendingMachine = new Models.Machine();
        if (formName != null) {
            pendingMachine.name = formName.getText().toString();
            pendingMachine.code = formCode.getText().toString();
            pendingMachine.location = formLocation.getText().toString();
            pendingMachine.description = formDescription.getText().toString();
            pendingMachine.notes = formNotes.getText().toString();
        }
    }

    private void saveMachine(Models.Machine machine) {
        if (machine.name == null || machine.name.trim().length() == 0) {
            Ui.toast(this, "Makine adı zorunludur");
            return;
        }
        if (machine.id == 0 && (pendingPhoto == null || pendingPhoto.length() == 0)) {
            Ui.toast(this, "Önce makinenin fotoğrafını çekin");
            return;
        }
        boolean isNew = machine.id == 0;
        machine.id = db.saveMachine(machine);
        if (pendingPhoto != null && pendingPhoto.length() > 0) {
            String path = ImageTools.importImage(pendingPhoto, Models.TYPE_MACHINE, machine.id);
            if (path != null) {
                machine.coverPath = path;
                db.saveMachine(machine);
                addFeaturesForSample(Models.TYPE_MACHINE, machine.id, path);
            }
        }
        pendingMachine = null;
        pendingPhoto = null;
        Ui.toast(this, isNew ? "Makine tanıtıldı. Şimdi parçalarını ekleyin." : "Makine güncellendi");
        showMachine(machine.id);
    }

    private void showPartForm(final Models.Part part, String photoPath) {
        current = "part_form";
        currentId = part.id;
        parentMachineId = part.machineId;
        pendingPart = part;
        pendingPhoto = photoPath;
        setHeader(part.id > 0 ? "Parçayı düzenle" : "Yeni parça", "Fotoğraf · kullanım bilgisi · makine", false);
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        LinearLayout step = Ui.card(this);
        step.setBackground(Ui.rounded(this, 0xffeffaf7, 18, 0x3300a896, 1));
        step.addView(Ui.text(this, part.id > 0 ? "Parça fotoğrafını güncelleyin" :
                "Önce parçanın fotoğrafını çekin", 16, Ui.CHARCOAL, true));
        TextView hint = Ui.text(this, "Parçayı tek başına ve net çekin. Kaydettikten sonra farklı açılardan " +
                "en az 3 eğitim fotoğrafı daha ekleyin.", 12, Ui.MUTED, false);
        Ui.margins(hint, 0, 5, 0, 12);
        step.addView(hint);
        String existing = photoPath != null ? photoPath : part.coverPath;
        if (existing != null && existing.length() > 0) {
            step.addView(imageBox(existing, 340, 180, IconView.GEAR, Ui.TEAL),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 180)));
        }
        View photo = Ui.outlineButton(this, existing == null ? "Parça fotoğrafı çek" : "Fotoğrafı yenile",
                IconView.CAMERA, Ui.TEAL, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        collectPartForm();
                        launchCamera("Parça fotoğrafı", "Parçayı çerçeveye yakın ve net yerleştirin", REQ_PART_PHOTO);
                    }
                });
        Ui.margins(photo, 0, 12, 0, 0);
        step.addView(photo);
        page.addView(step);

        LinearLayout fields = Ui.card(this);
        fields.addView(Ui.label(this, "Bağlı olduğu makine *"));
        final List<Models.Machine> machines = db.listMachines(null);
        formMachineSpinner = new Spinner(this);
        List<String> machineNames = new ArrayList<String>();
        int selectedIndex = 0;
        for (int i = 0; i < machines.size(); i++) {
            Models.Machine m = machines.get(i);
            machineNames.add(m.name + (m.code.length() > 0 ? " · " + m.code : ""));
            if (m.id == part.machineId) selectedIndex = i;
        }
        ArrayAdapter<String> machineAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, machineNames);
        machineAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        formMachineSpinner.setAdapter(machineAdapter);
        formMachineSpinner.setSelection(selectedIndex);
        formMachineSpinner.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        formMachineSpinner.setBackground(Ui.rounded(this, Ui.WHITE, 13, Ui.LINE, 1));
        Ui.margins(formMachineSpinner, 0, 6, 0, 12);
        fields.addView(formMachineSpinner);

        fields.addView(Ui.label(this, "Parça adı *"));
        final EditText name = Ui.input(this, "Örn. Ana mil rulmanı", false);
        name.setText(part.name);
        Ui.margins(name, 0, 6, 0, 12);
        fields.addView(name);
        fields.addView(Ui.label(this, "Parça kodu / Stok kodu"));
        final EditText code = Ui.input(this, "Örn. RLM-6204-2RS", false);
        code.setText(part.code);
        Ui.margins(code, 0, 6, 0, 12);
        fields.addView(code);
        fields.addView(Ui.label(this, "Nerede / ne işe yarar?"));
        final EditText usage = Ui.input(this, "Örn. Spindle ana milinde radyal yükü taşır", true);
        usage.setText(part.usageInfo);
        Ui.margins(usage, 0, 6, 0, 12);
        fields.addView(usage);
        fields.addView(Ui.label(this, "Açıklama"));
        final EditText description = Ui.input(this, "Malzeme, ölçü veya ayırt edici özellikler", true);
        description.setText(part.description);
        Ui.margins(description, 0, 6, 0, 12);
        fields.addView(description);
        fields.addView(Ui.label(this, "Bakım / değişim bilgisi"));
        final EditText maintenance = Ui.input(this, "Örn. 2000 saatte bir kontrol edilir", true);
        maintenance.setText(part.maintenanceInfo);
        Ui.margins(maintenance, 0, 6, 0, 12);
        fields.addView(maintenance);
        fields.addView(Ui.label(this, "Kritiklik"));
        formCriticality = new Spinner(this);
        String[] levels = new String[]{"Normal", "Orta", "Kritik"};
        ArrayAdapter<String> levelAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, levels);
        levelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        formCriticality.setAdapter(levelAdapter);
        for (int i = 0; i < levels.length; i++) if (levels[i].equals(part.criticality)) formCriticality.setSelection(i);
        formCriticality.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        formCriticality.setBackground(Ui.rounded(this, Ui.WHITE, 13, Ui.LINE, 1));
        Ui.margins(formCriticality, 0, 6, 0, 0);
        fields.addView(formCriticality);
        Ui.margins(fields, 0, 14, 0, 0);
        page.addView(fields);

        formName = name;
        formCode = code;
        formDescription = description;
        formUsage = usage;
        formMaintenance = maintenance;
        final long[] chosenMachine = new long[]{part.machineId > 0 ? part.machineId :
                (machines.isEmpty() ? 0 : machines.get(0).id)};
        formMachineSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < machines.size()) {
                    chosenMachine[0] = machines.get(position).id;
                    if (pendingPart != null) pendingPart.machineId = chosenMachine[0];
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        LinearLayout actions = Ui.row(this);
        View cancel = Ui.outlineButton(this, "Vazgeç", IconView.CLOSE, Ui.MUTED,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { onBackPressed(); }
                });
        actions.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View save = Ui.button(this, part.id > 0 ? "Değişiklikleri kaydet" : "Parçayı kaydet",
                IconView.CHECK, Ui.GOLD, Ui.CHARCOAL, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        collectPartForm();
                        pendingPart.machineId = chosenMachine[0];
                        savePart(pendingPart);
                    }
                });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        sp.leftMargin = Ui.dp(this, 10);
        actions.addView(save, sp);
        Ui.margins(actions, 0, 18, 0, 0);
        page.addView(actions);
        setContent(scroll, false);
    }

    private void collectPartForm() {
        if (pendingPart == null) pendingPart = new Models.Part();
        if (formName != null) {
            pendingPart.name = formName.getText().toString();
            pendingPart.code = formCode.getText().toString();
            pendingPart.usageInfo = formUsage.getText().toString();
            pendingPart.description = formDescription.getText().toString();
            pendingPart.maintenanceInfo = formMaintenance.getText().toString();
            if (formCriticality != null && formCriticality.getSelectedItem() != null) {
                pendingPart.criticality = formCriticality.getSelectedItem().toString();
            }
        }
        if (formMachineSpinner != null && formMachineSpinner.getSelectedItem() != null) {
            // selected machine is also tracked by the spinner callback
        }
    }

    private void savePart(Models.Part part) {
        if (part.name == null || part.name.trim().length() == 0) {
            Ui.toast(this, "Parça adı zorunludur");
            return;
        }
        if (part.machineId <= 0) {
            Ui.toast(this, "Parçanın bağlı olduğu makineyi seçin");
            return;
        }
        if (part.id == 0 && (pendingPhoto == null || pendingPhoto.length() == 0)) {
            Ui.toast(this, "Önce parçanın fotoğrafını çekin");
            return;
        }
        boolean isNew = part.id == 0;
        part.id = db.savePart(part);
        if (pendingPhoto != null && pendingPhoto.length() > 0) {
            String path = ImageTools.importImage(pendingPhoto, Models.TYPE_PART, part.id);
            if (path != null) {
                part.coverPath = path;
                db.savePart(part);
                addFeaturesForSample(Models.TYPE_PART, part.id, path);
            }
        }
        pendingPart = null;
        pendingPhoto = null;
        Ui.toast(this, isNew ? "Parça kaydedildi. Farklı açılardan örnek ekleyin." : "Parça güncellendi");
        showPart(part.id);
    }

    // ------------------------------------------------------------------ dataset / camera callbacks

    private void launchCamera(String title, String hint, int requestCode) {
        Intent intent = new Intent(this, CameraActivity.class);
        intent.putExtra(CameraActivity.EXTRA_TITLE, title);
        intent.putExtra(CameraActivity.EXTRA_HINT, hint);
        startActivityForResult(intent, requestCode);
    }

    private void launchSampleCamera(String type, long id) {
        pendingEntityId = id;
        if (Models.TYPE_MACHINE.equals(type)) {
            launchCamera("Makine eğitim fotoğrafı", "Farklı bir açı veya ışıkta çekin", REQ_MACHINE_SAMPLE);
        } else {
            launchCamera("Parça eğitim fotoğrafı", "Parçanın farklı bir yüzünü veya montajını çekin", REQ_PART_SAMPLE);
        }
    }

    private void addFeaturesForSample(String type, long entityId, String imagePath) {
        Bitmap bitmap = ImageTools.decodeFile(imagePath, 640);
        if (bitmap == null) return;
        byte[] features = Vision.trainingFeatures(bitmap);
        bitmap.recycle();
        db.addSample(type, entityId, imagePath, features);
    }

    private void addSampleAsync(final String type, final long entityId, final String sourcePath) {
        final ProgressDialog progress = ProgressDialog.show(this, "Veri seti",
                "Fotoğraf ve görsel parmak izi ekleniyor…", true, false);
        new Thread(new Runnable() {
            @Override public void run() {
                final String path = ImageTools.importImage(sourcePath, type, entityId);
                if (path != null) {
                    addFeaturesForSample(type, entityId, path);
                    if (Models.TYPE_MACHINE.equals(type)) {
                        Models.Machine m = db.getMachine(entityId);
                        if (m != null && (m.coverPath == null || m.coverPath.length() == 0)) {
                            m.coverPath = path;
                            db.saveMachine(m);
                        }
                    } else {
                        Models.Part p = db.getPart(entityId);
                        if (p != null && (p.coverPath == null || p.coverPath.length() == 0)) {
                            p.coverPath = path;
                            db.savePart(p);
                        }
                    }
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        progress.dismiss();
                        Ui.toast(MainActivity.this, path == null ? "Fotoğraf eklenemedi" :
                                "Eğitim fotoğrafı eklendi");
                        refreshCurrent();
                    }
                });
            }
        }).start();
    }

    private void showDataset() {
        current = "dataset";
        setHeader("Veri Seti", "Eğitim örnekleri ve yedekleme", false);
        buildBottomNav("machines");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        Models.Stats stats = db.stats();
        LinearLayout summary = Ui.card(this);
        summary.setBackground(Ui.gradient(this, Ui.CHARCOAL, Ui.CHARCOAL_DARK, 20));
        summary.addView(Ui.text(this, "Görsel hafıza", 18, Ui.WHITE, true));
        TextView counts = Ui.text(this, stats.machines + " makine · " + stats.parts + " parça · " +
                stats.samples + " eğitim fotoğrafı", 13, Ui.GOLD_LIGHT, false);
        Ui.margins(counts, 0, 6, 0, 0);
        summary.addView(counts);
        TextView privacy = Ui.text(this, "Tüm veri ve tanıma işlemi bu telefonda kalır. İnternet gerekmez.",
                12, 0xffc8cbcf, false);
        Ui.margins(privacy, 0, 10, 0, 0);
        summary.addView(privacy);
        page.addView(summary);

        LinearLayout addActions = Ui.row(this);
        View addMachine = Ui.button(this, "Makine ekle", IconView.MACHINE, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showMachineForm(new Models.Machine(), null); }
                });
        addActions.addView(addMachine, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View addPart = Ui.outlineButton(this, "Parça ekle", IconView.GEAR, Ui.TEAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { startNewPart(0); }
                });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        ap.leftMargin = Ui.dp(this, 10);
        addActions.addView(addPart, ap);
        Ui.margins(addActions, 0, 14, 0, 0);
        page.addView(addActions);

        TextView backupTitle = Ui.title(this, "Yedekleme ve aktarım");
        backupTitle.setTextSize(18);
        Ui.margins(backupTitle, 0, 22, 0, 10);
        page.addView(backupTitle);
        LinearLayout backup = Ui.card(this);
        backup.addView(backupRow("Veri setini ZIP olarak dışa aktar",
                "Fotoğraflar ve tanımlar · Drive'a kaydedilebilir", IconView.EXPORT, Ui.BLUE,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_TITLE, "MekotekGoz-VeriSeti.zip");
                        startActivityForResult(intent, REQ_EXPORT_ZIP);
                    }
                }));
        backup.addView(Ui.divider(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
        backup.addView(backupRow("ZIP yedeğinden geri yükle",
                "Kayıtlar mevcut veri setine eklenir", IconView.SAVE, Ui.TEAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/zip");
                        startActivityForResult(intent, REQ_IMPORT_ZIP);
                    }
                }));
        backup.addView(Ui.divider(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
        backup.addView(backupRow("Tanıma geçmişini CSV olarak aktar",
                "Excel ve üretim takip sistemleri için", IconView.CHART, Ui.ORANGE,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("text/csv");
                        intent.putExtra(Intent.EXTRA_TITLE, "MekotekGoz-Tanima-Gecmisi.csv");
                        startActivityForResult(intent, REQ_EXPORT_CSV);
                    }
                }));
        page.addView(backup);

        TextView machinesTitle = Ui.title(this, "Makine ve parça kapsamı");
        machinesTitle.setTextSize(18);
        Ui.margins(machinesTitle, 0, 22, 0, 10);
        page.addView(machinesTitle);
        List<Models.Machine> machines = db.listMachines(null);
        if (machines.isEmpty()) {
            page.addView(Ui.empty(this, IconView.DATASET, "Veri seti boş",
                    "Önce makine, ardından parçaları fotoğraflayarak başlayın.", "Makine ekle",
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { showMachineForm(new Models.Machine(), null); }
                    }));
        } else {
            for (Models.Machine m : machines) {
                LinearLayout row = Ui.card(this);
                LinearLayout line = Ui.row(this);
                line.addView(imageBox(m.coverPath, 54, 54, IconView.MACHINE, Ui.GOLD));
                LinearLayout texts = Ui.column(this);
                texts.addView(Ui.text(this, m.name, 15, Ui.INK, true));
                TextView count = Ui.text(this, m.partCount + " parça · " + m.sampleCount + " örnek",
                        12, Ui.MUTED, false);
                Ui.margins(count, 0, 4, 0, 0);
                texts.addView(count);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                tp.leftMargin = Ui.dp(this, 12);
                line.addView(texts, tp);
                line.addView(Ui.chip(this, m.sampleCount >= 3 ? "Hazır" : "Az örnek",
                        m.sampleCount >= 3 ? Ui.GREEN : Ui.ORANGE));
                row.addView(line);
                List<Models.Part> parts = db.listParts(m.id);
                for (Models.Part p : parts) {
                    TextView part = Ui.text(this, "  └ " + p.name + " · " + p.sampleCount + " örnek",
                            12, p.sampleCount >= 3 ? Ui.MUTED : Ui.ORANGE, false);
                    Ui.margins(part, 0, 8, 0, 0);
                    row.addView(part);
                }
                final long machineId = m.id;
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showMachine(machineId); }
                });
                Ui.margins(row, 0, 0, 0, 10);
                page.addView(row);
            }
        }
        setContent(scroll, true);
    }

    private View backupRow(String title, String subtitle, int icon, int color,
                           View.OnClickListener listener) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
        IconView iv = new IconView(this).icon(icon).tint(color).animated(true);
        row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, title, 14, Ui.INK, true));
        TextView sub = Ui.text(this, subtitle, 11, Ui.MUTED, false);
        Ui.margins(sub, 0, 3, 0, 0);
        texts.addView(sub);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 12);
        row.addView(texts, tp);
        row.addView(new IconView(this).icon(IconView.CHEVRON).tint(0xffb0b4bb),
                new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 22)));
        row.setOnClickListener(listener);
        return row;
    }

    // ------------------------------------------------------------------ history / settings

    private void showHistory() {
        current = "history";
        setHeader("Tanıma Geçmişi", "Kontrol ve üretim kayıtları", false);
        buildBottomNav("history");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        LinearLayout top = Ui.row(this);
        TextView title = Ui.title(this, "Kayıtlar");
        title.setTextSize(20);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final List<Models.Recognition> history = db.listRecognitions(0);
        if (!history.isEmpty()) {
            top.addView(Ui.iconButton(this, IconView.EXPORT, Ui.BLUE, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("text/csv");
                    intent.putExtra(Intent.EXTRA_TITLE, "MekotekGoz-Tanima-Gecmisi.csv");
                    startActivityForResult(intent, REQ_EXPORT_CSV);
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
            top.addView(Ui.iconButton(this, IconView.DELETE, Ui.RED, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(MainActivity.this, "Geçmiş temizlensin mi?",
                            "Tüm tanıma kayıtları ve tarama görüntüleri silinecek. Veri seti etkilenmez.",
                            "Temizle", new Runnable() {
                                @Override public void run() {
                                    db.clearRecognitions();
                                    showHistory();
                                }
                            });
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
        page.addView(top);
        if (history.isEmpty()) {
            page.addView(Ui.empty(this, IconView.HISTORY, "Henüz tanıma kaydı yok",
                    "Canlı tanıma ile bir makineyi veya parçayı okuttuğunuzda sonuç burada listelenir.",
                    "Kamerayı başlat", new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            startActivity(new Intent(MainActivity.this, RecognitionActivity.class));
                        }
                    }));
        } else {
            TextView summary = Ui.text(this, history.size() + " kayıt · En yeni üstte", 12, Ui.MUTED, false);
            Ui.margins(summary, 0, 6, 0, 12);
            page.addView(summary);
            for (Models.Recognition recognition : history) {
                View row = recognitionRow(recognition);
                Ui.margins(row, 0, 0, 0, 10);
                page.addView(row);
            }
        }
        setContent(scroll, true);
    }

    private void showChecks() {
        current = "checks";
        setHeader("Üretim Kontrolü", "Ürün bazlı görsel kontrol kayıtları", false);
        buildBottomNav("checks");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        LinearLayout top = Ui.row(this);
        TextView title = Ui.title(this, "Kontrol kayıtları");
        title.setTextSize(20);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final List<Models.ProductionCheck> checks = db.listProductionChecks(0);
        if (!checks.isEmpty()) {
            top.addView(Ui.iconButton(this, IconView.EXPORT, Ui.BLUE, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("text/csv");
                    intent.putExtra(Intent.EXTRA_TITLE, "MekotekGoz-Uretim-Kontrolleri.csv");
                    startActivityForResult(intent, REQ_EXPORT_CSV);
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
            top.addView(Ui.iconButton(this, IconView.DELETE, Ui.RED, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.confirm(MainActivity.this, "Kontrol kayıtları temizlensin mi?",
                            "Ürün bazlı üretim kontrol kayıtları silinecek. Veri seti etkilenmez.",
                            "Temizle", new Runnable() {
                                @Override public void run() {
                                    db.clearProductionChecks();
                                    showChecks();
                                }
                            });
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        }
        page.addView(top);
        if (checks.isEmpty()) {
            page.addView(Ui.empty(this, IconView.CHECK, "Henüz üretim kontrolü yok",
                    "Bir parçayı tanıttıktan sonra sonuç ekranındaki “Üretim kontrolü kaydet” " +
                            "düğmesiyle ürün/seri no ve kontrol sonucunu kaydedin.",
                    "Kamerayı başlat", new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            startActivity(new Intent(MainActivity.this, RecognitionActivity.class));
                        }
                    }));
        } else {
            TextView summary = Ui.text(this, checks.size() + " kontrol · en yeni üstte", 12,
                    Ui.MUTED, false);
            Ui.margins(summary, 0, 6, 0, 12);
            page.addView(summary);
            for (Models.ProductionCheck check : checks) {
                View row = checkRow(check);
                Ui.margins(row, 0, 0, 0, 10);
                page.addView(row);
            }
        }
        setContent(scroll, true);
    }

    private View checkRow(final Models.ProductionCheck check) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
        card.setBackground(Ui.rounded(this, Ui.WHITE, 17, Ui.LINE, 1));
        int icon = Models.TYPE_PART.equals(check.entityType) ? IconView.GEAR : IconView.MACHINE;
        int color = Models.TYPE_PART.equals(check.entityType) ? Ui.TEAL : Ui.GOLD;
        card.addView(imageBox(check.imagePath, 62, 62, icon, color));
        LinearLayout texts = Ui.column(this);
        TextView title = Ui.text(this, check.productCode.length() == 0 ? check.title :
                check.productCode, 14, Ui.INK, true);
        title.setMaxLines(1);
        texts.addView(title);
        TextView item = Ui.text(this, check.title + (check.machineInfo.length() == 0 ? "" :
                "\n" + check.machineInfo), 11, Ui.MUTED, false);
        item.setMaxLines(2);
        Ui.margins(item, 0, 3, 0, 0);
        texts.addView(item);
        if (check.note.length() > 0) {
            TextView note = Ui.text(this, check.note, 11, Ui.CHARCOAL, false);
            note.setMaxLines(2);
            Ui.margins(note, 0, 4, 0, 0);
            texts.addView(note);
        }
        TextView time = Ui.text(this, ImageTools.formatTime(check.createdAt), 10, 0xff9a9fa7, false);
        Ui.margins(time, 0, 5, 0, 0);
        texts.addView(time);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 11);
        card.addView(texts, tp);
        int statusColor = "Uygun".equals(check.status) ? Ui.GREEN :
                "Uygunsuz".equals(check.status) ? Ui.RED : Ui.ORANGE;
        card.addView(Ui.chip(this, check.status, statusColor));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Models.TYPE_MACHINE.equals(check.entityType) && db.getMachine(check.entityId) != null) {
                    showMachine(check.entityId);
                } else if (Models.TYPE_PART.equals(check.entityType) && db.getPart(check.entityId) != null) {
                    showPart(check.entityId);
                } else {
                    showCheckDetails(check);
                }
            }
        });
        Ui.press(card);
        return card;
    }

    private void showCheckDetails(Models.ProductionCheck check) {
        String message = check.title + "\n" + check.machineInfo + "\n\nDurum: " + check.status +
                (check.productCode.length() == 0 ? "" : "\nÜrün/seri no: " + check.productCode) +
                (check.note.length() == 0 ? "" : "\nNot: " + check.note) +
                "\n\n" + ImageTools.formatTime(check.createdAt);
        new AlertDialog.Builder(this).setTitle("Üretim kontrolü").setMessage(message)
                .setPositiveButton("Kapat", null).show();
    }

    private View recognitionRow(final Models.Recognition recognition) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
        card.setBackground(Ui.rounded(this, Ui.WHITE, 17, Ui.LINE, 1));
        int icon = Models.TYPE_PART.equals(recognition.entityType) ? IconView.GEAR :
                Models.TYPE_MACHINE.equals(recognition.entityType) ? IconView.MACHINE : IconView.WARNING;
        int color = Models.TYPE_PART.equals(recognition.entityType) ? Ui.TEAL :
                Models.TYPE_MACHINE.equals(recognition.entityType) ? Ui.GOLD : Ui.ORANGE;
        card.addView(imageBox(recognition.imagePath, 60, 60, icon, color));
        LinearLayout texts = Ui.column(this);
        TextView title = Ui.text(this, recognition.title, 14, Ui.INK, true);
        title.setMaxLines(1);
        texts.addView(title);
        TextView subtitle = Ui.text(this, recognition.subtitle, 11, Ui.MUTED, false);
        subtitle.setMaxLines(2);
        Ui.margins(subtitle, 0, 3, 0, 0);
        texts.addView(subtitle);
        TextView time = Ui.text(this, ImageTools.formatTime(recognition.createdAt), 10, 0xff9a9fa7, false);
        Ui.margins(time, 0, 5, 0, 0);
        texts.addView(time);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 11);
        card.addView(texts, tp);
        TextView confidence = Ui.chip(this, "%" + Vision.percent(recognition.confidence),
                recognition.confidence >= 0.62f ? Ui.GREEN : Ui.ORANGE);
        card.addView(confidence);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Models.TYPE_MACHINE.equals(recognition.entityType) && db.getMachine(recognition.entityId) != null) {
                    showMachine(recognition.entityId);
                } else if (Models.TYPE_PART.equals(recognition.entityType) && db.getPart(recognition.entityId) != null) {
                    showPart(recognition.entityId);
                } else {
                    showRecognitionDetails(recognition);
                }
            }
        });
        Ui.press(card);
        return card;
    }

    private void showRecognitionDetails(Models.Recognition recognition) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(recognition.title);
        String message = recognition.subtitle + "\n\n" + recognition.details + "\n\n" +
                ImageTools.formatTime(recognition.createdAt) + " · Benzerlik %" +
                Vision.percent(recognition.confidence);
        builder.setMessage(message);
        builder.setPositiveButton("Kapat", null);
        builder.show();
    }

    private void showSettings() {
        current = "settings";
        setHeader("Ayarlar", "Tanıma ve veri yönetimi", false);
        buildBottomNav("dashboard");
        ScrollView scroll = scrollContent();
        LinearLayout page = page(scroll);
        LinearLayout recognition = Ui.card(this);
        recognition.addView(Ui.text(this, "Tanıma hassasiyeti", 16, Ui.INK, true));
        TextView description = Ui.text(this, "Yüksek eşik daha az yanlış pozitif, düşük eşik daha fazla aday üretir. " +
                "Varsayılan değer: %62", 12, Ui.MUTED, false);
        Ui.margins(description, 0, 5, 0, 12);
        recognition.addView(description);
        final int[] threshold = new int[]{getSharedPreferences("settings", MODE_PRIVATE)
                .getInt("threshold", 62)};
        final TextView value = Ui.text(this, "%" + threshold[0], 22, Ui.GOLD, true);
        recognition.addView(value);
        SeekBar seek = new SeekBar(this);
        seek.setMax(45);
        seek.setProgress(threshold[0] - 40);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                threshold[0] = progress + 40;
                value.setText("%" + threshold[0]);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                getSharedPreferences("settings", MODE_PRIVATE).edit()
                        .putInt("threshold", threshold[0]).apply();
                Ui.toast(MainActivity.this, "Tanıma eşiği %" + threshold[0] + " olarak kaydedildi");
            }
        });
        recognition.addView(seek);
        page.addView(recognition);

        LinearLayout method = Ui.card(this);
        method.addView(Ui.text(this, "Tanıma yöntemi", 16, Ui.INK, true));
        Ui.infoRow(this, method, IconView.SCAN, Ui.TEAL, "Yerel görsel parmak izi",
                "Renk, kenar yapısı, doku ve algısal özet birlikte karşılaştırılır.");
        Ui.infoRow(this, method, IconView.SAVE, Ui.BLUE, "Çevrimdışı ve gizli",
                "Fotoğraflarınız cihazdan dışarı gönderilmez.");
        Ui.infoRow(this, method, IconView.INFO, Ui.GOLD, "En iyi sonuç için",
                "Her varlıkta 3–5 farklı açı kullanın; benzer parçaları aynı arka plan ve mesafeyle çekin.");
        Ui.margins(method, 0, 14, 0, 0);
        page.addView(method);

        LinearLayout data = Ui.card(this);
        data.addView(Ui.text(this, "Veri yönetimi", 16, Ui.INK, true));
        View backup = Ui.outlineButton(this, "Veri setini yedekle / Drive'a aktar", IconView.EXPORT,
                Ui.BLUE, new View.OnClickListener() {
                    @Override public void onClick(View v) { showDataset(); }
                });
        Ui.margins(backup, 0, 12, 0, 0);
        data.addView(backup);
        TextView about = Ui.text(this, "MEKOTEK GÖZ · Sürüm 1.0.0\nAndroid · Çevrimdışı görsel varlık takibi\n" +
                "MEKOTEK renkleri ve logosu kullanılmıştır.", 12, Ui.MUTED, false);
        Ui.margins(about, 0, 16, 0, 0);
        data.addView(about);
        Ui.margins(data, 0, 14, 0, 0);
        page.addView(data);
        setContent(scroll, true);
    }

    // ------------------------------------------------------------------ activity results / navigation

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null &&
                (requestCode == REQ_MACHINE_PHOTO || requestCode == REQ_PART_PHOTO ||
                        requestCode == REQ_MACHINE_SAMPLE || requestCode == REQ_PART_SAMPLE)) {
            String path = data.getStringExtra(CameraActivity.EXTRA_PATH);
            if (path == null) return;
            if (requestCode == REQ_MACHINE_PHOTO) {
                pendingPhoto = path;
                showMachineForm(pendingMachine == null ? new Models.Machine() : pendingMachine, path);
            } else if (requestCode == REQ_PART_PHOTO) {
                pendingPhoto = path;
                showPartForm(pendingPart == null ? new Models.Part() : pendingPart, path);
            } else if (requestCode == REQ_MACHINE_SAMPLE) {
                addSampleAsync(Models.TYPE_MACHINE, pendingEntityId, path);
            } else {
                addSampleAsync(Models.TYPE_PART, pendingEntityId, path);
            }
            return;
        }
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            if (requestCode == REQ_EXPORT_ZIP) {
                final ProgressDialog progress = ProgressDialog.show(this, "Yedekleniyor",
                        "Fotoğraflar ve tanımlar ZIP dosyasına yazılıyor…", true, false);
                DatasetExporter.exportZip(this, uri, db, new DatasetExporter.Callback() {
                    @Override public void done(boolean ok, String message) {
                        progress.dismiss();
                        Ui.toast(MainActivity.this, message);
                    }
                });
            } else if (requestCode == REQ_IMPORT_ZIP) {
                final ProgressDialog progress = ProgressDialog.show(this, "Geri yükleniyor",
                        "Yedek doğrulanıyor ve veri setine ekleniyor…", true, false);
                DatasetExporter.importZip(this, uri, db, new DatasetExporter.Callback() {
                    @Override public void done(boolean ok, String message) {
                        progress.dismiss();
                        Ui.toast(MainActivity.this, message);
                        if (ok) showDataset();
                    }
                });
            } else if (requestCode == REQ_EXPORT_CSV) {
                DatasetExporter.exportCsv(this, uri, db.listRecognitions(0), db.listProductionChecks(0),
                        new DatasetExporter.Callback() {
                            @Override public void done(boolean ok, String message) {
                                Ui.toast(MainActivity.this, message);
                            }
                        });
            }
        }
    }

    private void refreshCurrent() {
        if ("machine".equals(current) && currentId > 0) showMachine(currentId);
        else if ("part".equals(current) && currentId > 0) showPart(currentId);
        else if ("machines".equals(current)) showMachines();
        else if ("dataset".equals(current)) showDataset();
        else if ("checks".equals(current)) showChecks();
        else if ("history".equals(current)) showHistory();
        else if ("dashboard".equals(current)) showDashboard();
    }

    @Override
    public void onBackPressed() {
        if ("dashboard".equals(current)) {
            super.onBackPressed();
        } else if ("machine".equals(current)) {
            showMachines();
        } else if ("part".equals(current)) {
            if (parentMachineId > 0) showMachine(parentMachineId);
            else showMachines();
        } else if ("machine_form".equals(current)) {
            if (currentId > 0) showMachine(currentId);
            else showMachines();
        } else if ("part_form".equals(current)) {
            if (currentId > 0) showPart(currentId);
            else if (parentMachineId > 0) showMachine(parentMachineId);
            else showMachines();
        } else if ("checks".equals(current) || "history".equals(current)) {
            showDashboard();
        } else {
            showDashboard();
        }
    }
}