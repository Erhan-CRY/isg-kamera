package com.mekotek.goz;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Live on-device recognition screen. */
public class RecognitionActivity extends Activity implements CameraController.ErrorCallback {
    private static final int REQ_OPEN = 71;
    private CameraController camera;
    private Db db;
    private List<Models.Sample> samples = new ArrayList<Models.Sample>();
    private TextView status;
    private TextView datasetInfo;
    private ProgressBar progress;
    private LinearLayout scanButton;
    private Switch autoSwitch;
    private FrameLayout resultLayer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean scanBusy;
    private boolean resultVisible;
    private boolean destroyed;
    private String lastAutoKey = "";
    private long lastAutoTime;

    private final Runnable autoRunnable = new Runnable() {
        @Override public void run() {
            if (destroyed || !autoSwitch.isChecked() || resultVisible) return;
            scan(true);
            handler.postDelayed(this, 3200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = Db.getInstance(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff101214);
        Ui.applySystemInsets(root);

        android.view.TextureView texture = new android.view.TextureView(this);
        root.addView(texture, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(new ScanOverlay(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 20));
        top.setBackgroundColor(0x8c000000);
        top.addView(Ui.iconButton(this, IconView.CLOSE, Ui.WHITE, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        LinearLayout titles = Ui.column(this);
        titles.addView(Ui.text(this, "Canlı Tanıma", 18, Ui.WHITE, true));
        TextView sub = Ui.text(this, "Makine ve parça veri setinizle çevrimdışı karşılaştırır", 11,
                0xffd0d2d6, false);
        Ui.margins(sub, 0, 2, 0, 0);
        titles.addView(sub);
        LinearLayout.LayoutParams titlesParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titlesParams.leftMargin = Ui.dp(this, 12);
        top.addView(titles, titlesParams);
        IconView scanIcon = new IconView(this).icon(IconView.SCAN).tint(Ui.TEAL).animated(true);
        top.addView(scanIcon, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        root.addView(top, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        LinearLayout bottom = Ui.column(this);
        bottom.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 20));
        bottom.setBackgroundColor(0xd9151719);
        LinearLayout autoRow = Ui.row(this);
        LinearLayout autoTexts = Ui.column(this);
        autoTexts.addView(Ui.text(this, "Otomatik tarama", 14, Ui.WHITE, true));
        TextView autoSub = Ui.text(this, "Her 3 saniyede bir kamerayı kontrol eder", 11,
                0xffa9adb4, false);
        Ui.margins(autoSub, 0, 2, 0, 0);
        autoTexts.addView(autoSub);
        autoRow.addView(autoTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        autoSwitch = new Switch(this);
        autoRow.addView(autoSwitch);
        bottom.addView(autoRow);

        status = Ui.text(this, "Nesneyi çerçeveye ortalayın ve taratın", 13, 0xffe1e3e6, false);
        status.setGravity(Gravity.CENTER);
        Ui.margins(status, 0, 14, 0, 10);
        bottom.addView(status);

        scanButton = Ui.button(this, "Şimdi tanı", IconView.SCAN, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { scan(false); }
                });
        bottom.addView(scanButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout progressRow = Ui.row(this);
        progressRow.setGravity(Gravity.CENTER);
        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        progressRow.addView(progress, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        datasetInfo = Ui.text(this, "Veri seti yükleniyor…", 11, 0xffa9adb4, false);
        Ui.margins(datasetInfo, 8, 0, 0, 0);
        progressRow.addView(datasetInfo);
        Ui.margins(progressRow, 0, 10, 0, 0);
        bottom.addView(progressRow);
        root.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        resultLayer = new FrameLayout(this);
        resultLayer.setVisibility(View.GONE);
        root.addView(resultLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        camera = new CameraController(this, texture, this);
        autoSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean checked) {
                handler.removeCallbacks(autoRunnable);
                if (checked && !resultVisible) {
                    status.setText("Otomatik tarama açık · ilk kontrol yapılıyor");
                    handler.postDelayed(autoRunnable, 600);
                } else if (!checked) {
                    status.setText("Nesneyi çerçeveye ortalayın ve taratın");
                }
            }
        });
        refreshSamples();
    }

    private void refreshSamples() {
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Models.Sample> loaded = db.listAllSamples();
                handler.post(new Runnable() {
                    @Override public void run() {
                        samples = loaded;
                        datasetInfo.setText(samples.size() + " eğitim fotoğrafı · " +
                                db.stats().machines + " makine · " + db.stats().parts + " parça");
                        progress.setVisibility(View.GONE);
                    }
                });
            }
        }).start();
    }

    private void scan(final boolean automatic) {
        if (scanBusy || destroyed) return;
        if (samples.isEmpty()) {
            showEmptyDataset();
            autoSwitch.setChecked(false);
            return;
        }
        scanBusy = true;
        progress.setVisibility(View.VISIBLE);
        datasetInfo.setText("Görüntü işleniyor…");
        if (!automatic) status.setText("Fotoğraf alınıyor…");
        camera.capture(new CameraController.CaptureCallback() {
            @Override public void onCapture(byte[] jpeg) {
                final String path = ImageTools.saveBytes(jpeg, ImageTools.recognitionDir(), "scan");
                if (path == null) {
                    onError("Tarama görüntüsü kaydedilemedi.");
                    return;
                }
                new Thread(new Runnable() {
                    @Override public void run() {
                        final Bitmap bitmap = ImageTools.decodeFile(path, 640);
                        final List<Models.Match> matches = bitmap == null ?
                                new ArrayList<Models.Match>() : Vision.recognize(bitmap, samples);
                        handler.post(new Runnable() {
                            @Override public void run() { handleMatches(path, matches, automatic); }
                        });
                    }
                }).start();
            }
            @Override public void onError(String message) {
                scanBusy = false;
                progress.setVisibility(View.GONE);
                datasetInfo.setText(samples.size() + " eğitim fotoğrafı hazır");
                if (!automatic) status.setText(message);
            }
        });
    }

    private void handleMatches(String imagePath, List<Models.Match> matches, boolean automatic) {
        scanBusy = false;
        progress.setVisibility(View.GONE);
        datasetInfo.setText(samples.size() + " eğitim fotoğrafı · çevrimdışı");
        if (matches.isEmpty()) {
            showUnknown(imagePath, null, automatic);
            return;
        }
        Models.Match top = matches.get(0);
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        int threshold = prefs.getInt("threshold", 62);
        boolean known = Vision.percent(top.score) >= threshold;
        if (!known) {
            showUnknown(imagePath, matches, automatic);
            return;
        }
        Models.Recognition recognition = buildRecognition(top, imagePath);
        String key = top.entityType + ":" + top.entityId;
        boolean save = !automatic || !key.equals(lastAutoKey) ||
                System.currentTimeMillis() - lastAutoTime > 15000;
        if (save) {
            db.addRecognition(recognition);
            lastAutoKey = key;
            lastAutoTime = System.currentTimeMillis();
        }
        if (automatic) {
            autoSwitch.setChecked(false);
            status.setText("Eşleşme bulundu · sonucu inceleyin");
        }
        showKnown(recognition, top, matches, imagePath);
    }

    private Models.Recognition buildRecognition(Models.Match match, String imagePath) {
        Models.Recognition r = new Models.Recognition();
        r.entityType = match.entityType;
        r.entityId = match.entityId;
        r.confidence = match.score;
        r.imagePath = imagePath;
        r.createdAt = System.currentTimeMillis();
        if (Models.TYPE_PART.equals(match.entityType)) {
            Models.Part p = db.getPart(match.entityId);
            if (p != null) {
                r.title = p.name;
                r.subtitle = "Kullanıldığı makine: " + p.machineName +
                        (p.machineCode.length() > 0 ? " · " + p.machineCode : "");
                StringBuilder details = new StringBuilder();
                if (p.code.length() > 0) details.append("Parça kodu: ").append(p.code).append("\n");
                if (p.usageInfo.length() > 0) details.append("Kullanım: ").append(p.usageInfo).append("\n");
                if (p.description.length() > 0) details.append(p.description).append("\n");
                if (p.maintenanceInfo.length() > 0) details.append("Bakım: ").append(p.maintenanceInfo);
                r.details = details.toString().trim();
            }
        } else {
            Models.Machine m = db.getMachine(match.entityId);
            if (m != null) {
                r.title = m.name;
                r.subtitle = "Makine" +
                        (m.code.length() > 0 ? " · " + m.code : "") +
                        (m.location.length() > 0 ? " · " + m.location : "");
                StringBuilder details = new StringBuilder();
                if (m.description.length() > 0) details.append(m.description).append("\n");
                if (m.notes.length() > 0) details.append(m.notes).append("\n");
                details.append(m.partCount).append(" kayıtlı parça · ").append(m.sampleCount)
                        .append(" eğitim fotoğrafı");
                r.details = details.toString().trim();
            }
        }
        return r;
    }

    private void showKnown(Models.Recognition recognition, Models.Match top,
                           List<Models.Match> matches, String savedImagePath) {
        LinearLayout card = baseResultCard();
        LinearLayout header = Ui.row(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        header.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 76)));
        ImageTools.loadInto(image, savedImagePath != null ? savedImagePath : recognition.imagePath);
        LinearLayout titleBox = Ui.column(this);
        TextView chip = Ui.chip(this, Models.TYPE_PART.equals(recognition.entityType) ?
                "PARÇA TANIMLANDI" : "MAKİNE TANIMLANDI", Ui.TEAL);
        titleBox.addView(chip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = Ui.text(this, recognition.title.length() == 0 ? "Kayıt" : recognition.title,
                21, Ui.INK, true);
        Ui.margins(title, 0, 6, 0, 0);
        titleBox.addView(title);
        TextView confidence = Ui.text(this, "%" + Vision.percent(top.score) + " benzerlik", 13,
                Ui.GOLD, true);
        Ui.margins(confidence, 0, 3, 0, 0);
        titleBox.addView(confidence);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = Ui.dp(this, 12);
        header.addView(titleBox, titleParams);
        card.addView(header);

        TextView subtitle = Ui.text(this, recognition.subtitle, 14, Ui.CHARCOAL, true);
        Ui.margins(subtitle, 0, 14, 0, 0);
        card.addView(subtitle);
        if (recognition.details.length() > 0) {
            TextView details = Ui.text(this, recognition.details, 13, Ui.MUTED, false);
            Ui.margins(details, 0, 8, 0, 0);
            card.addView(details);
        }
        addAlternatives(card, matches);
        addActionButtons(card, recognition);
        presentResult(card);
    }

    private void showUnknown(String imagePath, List<Models.Match> matches, boolean automatic) {
        if (automatic) autoSwitch.setChecked(false);
        Models.Recognition recognition = new Models.Recognition();
        recognition.entityType = Models.TYPE_UNKNOWN;
        recognition.title = "Eşleşme bulunamadı";
        recognition.subtitle = "Bu görüntü veri setindeki kayıtlara yeterince benzemiyor.";
        recognition.confidence = matches == null || matches.isEmpty() ? 0 : matches.get(0).score;
        recognition.imagePath = imagePath;
        recognition.createdAt = System.currentTimeMillis();
        recognition.details = "Daha net ve yakın bir fotoğraf deneyin. Nesne yeni ise önce veri setine ekleyin.";
        db.addRecognition(recognition);
        LinearLayout card = baseResultCard();
        LinearLayout header = Ui.row(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ImageTools.loadInto(image, imagePath);
        header.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 76)));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.chip(this, "TANINMADI · DÜŞÜK BENZERLİK", Ui.ORANGE));
        TextView title = Ui.text(this, "Emin değilim", 22, Ui.INK, true);
        Ui.margins(title, 0, 8, 0, 0);
        texts.addView(title);
        TextView sub = Ui.text(this, "Yanlış bir kayıt söylemek yerine sonucu düşük güvenle işaretledim.",
                13, Ui.MUTED, false);
        Ui.margins(sub, 0, 5, 0, 0);
        texts.addView(sub);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        textParams.leftMargin = Ui.dp(this, 12);
        header.addView(texts, textParams);
        card.addView(header);
        if (matches != null && !matches.isEmpty()) addAlternatives(card, matches);
        LinearLayout actions = Ui.row(this);
        View close = Ui.outlineButton(this, "Yeniden tara", IconView.CAMERA, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dismissResult(); }
                });
        actions.addView(close, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View add = Ui.button(this, "Veri setine git", IconView.PLUS, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openMain(null, 0); }
                });
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        addParams.leftMargin = Ui.dp(this, 10);
        actions.addView(add, addParams);
        Ui.margins(actions, 0, 16, 0, 0);
        card.addView(actions);
        presentResult(card);
    }

    private void showEmptyDataset() {
        LinearLayout card = baseResultCard();
        LinearLayout empty = Ui.empty(this, IconView.DATASET, "Önce veri seti oluşturun",
                "Bir makinenin ve parçalarının fotoğrafını çekip tanımlayın. Sonra kamera burada tanısın.",
                "Veri seti oluştur", new View.OnClickListener() {
                    @Override public void onClick(View v) { openMain(null, 0); }
                });
        card.addView(empty);
        presentResult(card);
    }

    private LinearLayout baseResultCard() {
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 22));
        card.setBackground(Ui.rounded(this, Ui.WHITE, 26, 0, 0));
        View handle = new View(this);
        handle.setBackground(Ui.rounded(this, 0xffd7d9de, 4, 0, 0));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = Ui.dp(this, 14);
        card.addView(handle, hp);
        return card;
    }

    private void addAlternatives(LinearLayout card, List<Models.Match> matches) {
        if (matches == null || matches.size() < 2) return;
        StringBuilder builder = new StringBuilder("Diğer olasılıklar: ");
        int count = 0;
        for (int i = 1; i < matches.size() && count < 2; i++) {
            Models.Match match = matches.get(i);
            String name = null;
            if (Models.TYPE_PART.equals(match.entityType)) {
                Models.Part p = db.getPart(match.entityId);
                if (p != null) name = p.name;
            } else {
                Models.Machine m = db.getMachine(match.entityId);
                if (m != null) name = m.name;
            }
            if (name != null) {
                if (count > 0) builder.append(" · ");
                builder.append(name).append(" %").append(Vision.percent(match.score));
                count++;
            }
        }
        if (count > 0) {
            TextView alternatives = Ui.text(this, builder.toString(), 11, Ui.MUTED, false);
            Ui.margins(alternatives, 0, 12, 0, 0);
            card.addView(alternatives);
        }
    }

    private void addActionButtons(LinearLayout card, final Models.Recognition recognition) {
        LinearLayout actions = Ui.row(this);
        View again = Ui.outlineButton(this, "Yeniden tara", IconView.CAMERA, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dismissResult(); }
                });
        actions.addView(again, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View open = Ui.button(this, "Varlığı aç", IconView.CHEVRON, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        openMain(recognition.entityType, recognition.entityId);
                    }
                });
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        openParams.leftMargin = Ui.dp(this, 10);
        actions.addView(open, openParams);
        Ui.margins(actions, 0, 16, 0, 0);
        card.addView(actions);
        View check = Ui.outlineButton(this, "Üretim kontrolü kaydet", IconView.CHECK, Ui.TEAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showProductionCheck(recognition); }
                });
        Ui.margins(check, 0, 10, 0, 0);
        card.addView(check);
    }

    private void showProductionCheck(final Models.Recognition recognition) {
        LinearLayout form = Ui.column(this);
        int pad = Ui.dp(this, 20);
        form.setPadding(pad, Ui.dp(this, 8), pad, 0);
        TextView info = Ui.text(this, recognition.title + "\n" + recognition.subtitle, 13, Ui.MUTED, false);
        form.addView(info);
        form.addView(Ui.label(this, "Ürün / seri no"));
        final android.widget.EditText product = Ui.input(this, "Örn. ÜRÜN-2026-00125", false);
        Ui.margins(product, 0, 6, 0, 12);
        form.addView(product);
        form.addView(Ui.label(this, "Kontrol sonucu"));
        final Spinner status = new Spinner(this);
        final String[] levels = new String[]{"Uygun", "Kontrol gerekli", "Uygunsuz"};
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, levels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        status.setAdapter(adapter);
        status.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        status.setBackground(Ui.rounded(this, Ui.WHITE, 13, Ui.LINE, 1));
        Ui.margins(status, 0, 6, 0, 12);
        form.addView(status);
        form.addView(Ui.label(this, "Kontrol notu"));
        final android.widget.EditText note = Ui.input(this, "Ölçüm, gözlem veya operatör notu", true);
        Ui.margins(note, 0, 6, 0, 0);
        form.addView(note);
        new AlertDialog.Builder(this)
                .setTitle("Üretim kontrolü")
                .setView(form)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Kaydet", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        Models.ProductionCheck check = new Models.ProductionCheck();
                        check.entityType = recognition.entityType;
                        check.entityId = recognition.entityId;
                        check.title = recognition.title;
                        check.machineInfo = recognition.subtitle;
                        check.productCode = product.getText().toString();
                        check.status = status.getSelectedItem().toString();
                        check.note = note.getText().toString();
                        check.imagePath = ImageTools.copyFile(recognition.imagePath,
                                ImageTools.recognitionDir(), "check");
                        check.confidence = recognition.confidence;
                        check.createdAt = System.currentTimeMillis();
                        db.addProductionCheck(check);
                        Ui.toast(RecognitionActivity.this, "Üretim kontrolü kaydedildi");
                    }
                }).show();
    }

    private void presentResult(LinearLayout card) {
        resultLayer.removeAllViews();
        View dim = new View(this);
        dim.setBackgroundColor(0x88000000);
        dim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissResult(); }
        });
        resultLayer.addView(dim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        resultLayer.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        resultLayer.setVisibility(View.VISIBLE);
        resultVisible = true;
        handler.removeCallbacks(autoRunnable);
        scroll.setTranslationY(Ui.dp(this, 380));
        scroll.animate().translationY(0).setDuration(300).start();
    }

    private void dismissResult() {
        if (!resultVisible) return;
        resultLayer.animate().alpha(0f).setDuration(170).withEndAction(new Runnable() {
            @Override public void run() {
                resultLayer.setVisibility(View.GONE);
                resultLayer.setAlpha(1f);
                resultLayer.removeAllViews();
                resultVisible = false;
                status.setText("Nesneyi çerçeveye ortalayın ve taratın");
                if (autoSwitch.isChecked()) handler.postDelayed(autoRunnable, 500);
            }
        }).start();
    }

    private void openMain(String type, long id) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (type != null) {
            intent.putExtra("open_type", type);
            intent.putExtra("open_id", id);
        } else {
            intent.putExtra("open_dataset", true);
        }
        startActivityForResult(intent, REQ_OPEN);
        finish();
    }

    @Override public void onCameraError(String message) {
        status.setText(message);
        scanBusy = false;
        progress.setVisibility(View.GONE);
    }

    @Override protected void onStart() {
        super.onStart();
        if (camera != null) camera.start();
    }

    @Override protected void onStop() {
        handler.removeCallbacks(autoRunnable);
        if (camera != null) camera.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacks(autoRunnable);
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 41) {
            if (grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                camera.start();
            } else {
                onCameraError("Kamera izni verilmedi. Tanıma için kamera erişimi gereklidir.");
            }
        }
    }

    private static class ScanOverlay extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase;
        private final android.animation.ValueAnimator animator;

        ScanOverlay(Activity activity) {
            super(activity);
            animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(2200);
            animator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            animator.setInterpolator(new android.view.animation.LinearInterpolator());
            animator.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                    phase = (Float) animation.getAnimatedValue();
                    invalidate();
                }
            });
            animator.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float side = Math.min(w * 0.78f, h * 0.37f);
            float left = (w - side) / 2f;
            float top = h * 0.18f;
            float right = left + side;
            float bottom = top + side;
            paint.setColor(0x66000000);
            canvas.drawRect(0, 0, w, top, paint);
            canvas.drawRect(0, top, left, bottom, paint);
            canvas.drawRect(right, top, w, bottom, paint);
            canvas.drawRect(0, bottom, w, h, paint);
            paint.setColor(Ui.TEAL);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 2));
            float len = Ui.dp(getContext(), 28);
            canvas.drawLine(left, top, left + len, top, paint);
            canvas.drawLine(left, top, left, top + len, paint);
            canvas.drawLine(right, top, right - len, top, paint);
            canvas.drawLine(right, top, right, top + len, paint);
            canvas.drawLine(left, bottom, left + len, bottom, paint);
            canvas.drawLine(left, bottom, left, bottom - len, paint);
            canvas.drawLine(right, bottom, right - len, bottom, paint);
            canvas.drawLine(right, bottom, right, bottom - len, paint);
            float y = top + 8 + (side - 16) * phase;
            paint.setColor(0x9935e6cf);
            paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
            canvas.drawLine(left + 8, y, right - 8, y, paint);
        }

        @Override protected void onDetachedFromWindow() {
            animator.cancel();
            super.onDetachedFromWindow();
        }
    }
}