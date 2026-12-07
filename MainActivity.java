package com.macedo.firelauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private RecyclerView rvApps;
    private TextView txtClock, txtDate, txtNetwork, txtSectionTitle;
    private SharedPreferences prefs;
    private final Handler handler = new Handler();
    private List<AppItem> allApps = new ArrayList<>();
    private AppAdapter adapter;
    private boolean showingOnlyFavorites = false;

    public static class AppItem {
        String label;
        String packageName;
        Drawable icon;
        boolean isFavorite;

        AppItem(String label, String packageName, Drawable icon, boolean isFavorite) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isFavorite = isFavorite;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("FireLauncherPrefs", MODE_PRIVATE);

        rvApps = findViewById(R.id.rvApps);
        txtClock = findViewById(R.id.txtClock);
        txtDate = findViewById(R.id.txtDate);
        txtNetwork = findViewById(R.id.txtNetwork);
        txtSectionTitle = findViewById(R.id.txtSectionTitle);

        rvApps.setLayoutManager(new GridLayoutManager(this, 6));
        rvApps.setHasFixedSize(true);

        setupQuickActions();
        startClockAndStatusUpdater();
        loadInstalledApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadInstalledApps();
        updateNetworkStatus();
    }

    private void setupQuickActions() {
        findViewById(R.id.btnFilterFav).setOnClickListener(v -> {
            showingOnlyFavorites = !showingOnlyFavorites;
            txtSectionTitle.setText(showingOnlyFavorites ? "★ FAVORITOS" : "TODOS OS APLICATIVOS");
            filterAndDisplayApps();
        });

        findViewById(R.id.btnWifi).setOnClickListener(v -> openSystemSetting(Settings.ACTION_WIFI_SETTINGS));
        findViewById(R.id.btnBluetooth).setOnClickListener(v -> openSystemSetting(Settings.ACTION_BLUETOOTH_SETTINGS));
        findViewById(R.id.btnDisplay).setOnClickListener(v -> openSystemSetting(Settings.ACTION_DISPLAY_SETTINGS));
        findViewById(R.id.btnApps).setOnClickListener(v -> openSystemSetting(Settings.ACTION_APPLICATION_SETTINGS));

        findViewById(R.id.btnMirror).setOnClickListener(v -> {
            try {
                Intent intent = new Intent("android.settings.CAST_SETTINGS");
                startActivity(intent);
            } catch (Exception e) {
                try {
                    Intent fireMirror = getPackageManager().getLaunchIntentForPackage("com.amazon.wcast.sink");
                    if (fireMirror != null) startActivity(fireMirror);
                    else Toast.makeText(this, "Espelhamento indisponível neste modelo", Toast.LENGTH_SHORT).show();
                } catch (Exception ex) {
                    Toast.makeText(this, "Use o atalho segurando HOME", Toast.LENGTH_SHORT).show();
                }
            }
        });

        findViewById(R.id.btnSettings).setOnClickListener(v -> openSystemSetting(Settings.ACTION_SETTINGS));
    }

    private void openSystemSetting(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ex) {
                Toast.makeText(this, "Configuração bloqueada pelo sistema", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startClockAndStatusUpdater() {
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
                SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, dd MMM", new Locale("pt", "BR"));
                Date now = new Date();
                txtClock.setText(timeFmt.format(now));
                txtDate.setText(dateFmt.format(now).toUpperCase());
                updateNetworkStatus();
                handler.postDelayed(this, 10000);
            }
        };
        handler.post(runnable);
    }

    private void updateNetworkStatus() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo activeNetwork = cm != null ? cm.getActiveNetworkInfo() : null;
            if (activeNetwork != null && activeNetwork.isConnected()) {
                if (activeNetwork.getType() == ConnectivityManager.TYPE_WIFI) {
                    txtNetwork.setText("● WI-FI CONECTADO");
                    txtNetwork.setTextColor(Color.parseColor("#4ADE80"));
                } else if (activeNetwork.getType() == ConnectivityManager.TYPE_ETHERNET) {
                    txtNetwork.setText("● CABO ETHERNET");
                    txtNetwork.setTextColor(Color.parseColor("#38BDF8"));
                } else {
                    txtNetwork.setText("● ONLINE");
                    txtNetwork.setTextColor(Color.parseColor("#4ADE80"));
                }
            } else {
                txtNetwork.setText("● OFFLINE");
                txtNetwork.setTextColor(Color.parseColor("#F87171"));
            }
        } catch (Exception e) {
            txtNetwork.setText("● FIRE OS");
        }
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Set<String> favorites = prefs.getStringSet("favorites", new HashSet<>());
        Map<String, AppItem> appMap = new LinkedHashMap<>();

        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> standardApps = pm.queryIntentActivities(mainIntent, 0);

        Intent leanbackIntent = new Intent(Intent.ACTION_MAIN, null);
        leanbackIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> tvApps = pm.queryIntentActivities(leanbackIntent, 0);

        List<ResolveInfo> combined = new ArrayList<>();
        combined.addAll(tvApps);
        combined.addAll(standardApps);

        for (ResolveInfo info : combined) {
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            if (!appMap.containsKey(pkg)) {
                String label = info.loadLabel(pm).toString();
                Drawable icon = null;
                try {
                    icon = info.activityInfo.loadBanner(pm);
                } catch (Exception ignored) {}
                if (icon == null) {
                    icon = info.loadIcon(pm);
                }
                appMap.put(pkg, new AppItem(label, pkg, icon, favorites.contains(pkg)));
            }
        }

        allApps = new ArrayList<>(appMap.values());
        sortApps();
        filterAndDisplayApps();
    }

    private void sortApps() {
        Collections.sort(allApps, (a, b) -> {
            if (a.isFavorite != b.isFavorite) {
                return a.isFavorite ? -1 : 1;
            }
            return a.label.compareToIgnoreCase(b.label);
        });
    }

    private void filterAndDisplayApps() {
        List<AppItem> listToShow = new ArrayList<>();
        for (AppItem item : allApps) {
            if (!showingOnlyFavorites || item.isFavorite) {
                listToShow.add(item);
            }
        }
        adapter = new AppAdapter(listToShow);
        rvApps.setAdapter(adapter);
    }

    private void toggleFavorite(AppItem app) {
        Set<String> favorites = new HashSet<>(prefs.getStringSet("favorites", new HashSet<>()));
        if (favorites.contains(app.packageName)) {
            favorites.remove(app.packageName);
            app.isFavorite = false;
            Toast.makeText(this, "Removido dos favoritos", Toast.LENGTH_SHORT).show();
        } else {
            favorites.add(app.packageName);
            app.isFavorite = true;
            Toast.makeText(this, "Adicionado aos favoritos", Toast.LENGTH_SHORT).show();
        }
        prefs.edit().putStringSet("favorites", favorites).apply();
        sortApps();
        filterAndDisplayApps();
    }

    private void showAppOptionsDialog(AppItem app) {
        String[] options = {
                app.isFavorite ? "Remover dos Favoritos" : "Fixar nos Favoritos",
                "Informações / Forçar Parada / Limpar Cache",
                "Desinstalar Aplicativo"
        };

        new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        toggleFavorite(app);
                    } else if (which == 1) {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.parse("package:" + app.packageName));
                        startActivity(intent);
                    } else if (which == 2) {
                        Intent intent = new Intent(Intent.ACTION_DELETE);
                        intent.setData(Uri.parse("package:" + app.packageName));
                        startActivity(intent);
                    }
                })
                .show();
    }

    private void launchApp(AppItem app) {
        PackageManager pm = getPackageManager();
        Intent launchIntent = pm.getLeanbackLaunchIntentForPackage(app.packageName);
        if (launchIntent == null) {
            launchIntent = pm.getLaunchIntentForPackage(app.packageName);
        }
        if (launchIntent != null) {
            startActivity(launchIntent);
        } else {
            Toast.makeText(this, "Não foi possível abrir " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (showingOnlyFavorites) {
            showingOnlyFavorites = false;
            txtSectionTitle.setText("TODOS OS APLICATIVOS");
            filterAndDisplayApps();
        }
    }

    private class AppAdapter extends RecyclerView.Adapter<AppAdapter.ViewHolder> {
        private final List<AppItem> items;

        AppAdapter(List<AppItem> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            AppItem app = items.get(position);
            holder.txtName.setText((app.isFavorite ? "★ " : "") + app.label);
            holder.imgIcon.setImageDrawable(app.icon);

            holder.itemView.setOnClickListener(v -> launchApp(app));

            holder.itemView.setOnLongClickListener(v -> {
                showAppOptionsDialog(app);
                return true;
            });

            holder.itemView.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                    showAppOptionsDialog(app);
                    return true;
                }
                return false;
            });

            holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) {
                    v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
                    holder.cardContainer.setBackgroundColor(Color.parseColor("#2563EB"));
                    holder.txtName.setTextColor(Color.WHITE);
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
                    holder.cardContainer.setBackgroundColor(Color.parseColor("#16181D"));
                    holder.txtName.setTextColor(Color.parseColor("#CBD5E1"));
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            ImageView imgIcon;
            TextView txtName;
            View cardContainer;

            ViewHolder(View itemView) {
                super(itemView);
                imgIcon = itemView.findViewById(R.id.imgAppIcon);
                txtName = itemView.findViewById(R.id.txtAppName);
                cardContainer = itemView.findViewById(R.id.cardContainer);
            }
        }
    }
}
