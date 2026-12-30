package tv.orbit.launcher.data;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import java.net.URISyntaxException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tv.orbit.launcher.domain.Film;
import tv.orbit.launcher.domain.FilmCatalog;
import tv.orbit.launcher.domain.ServiceLink;

/** Fetch snapshots off the UI thread. Only explicit user actions dispatch intents. */
public final class OrbitSources {
    private final Context context;
    private final PackageManager pm;

    public OrbitSources(Context context) {
        this.context = context.getApplicationContext();
        this.pm = this.context.getPackageManager();
    }

    public List<Film> films() { return FilmCatalog.all(); }

    public List<TvApp> apps() {
        List<TvApp> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<String> tvPackages = new HashSet<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            boolean tv = category.equals(Intent.CATEGORY_LEANBACK_LAUNCHER);
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            List<ResolveInfo> matches;
            try {
                matches = pm.queryIntentActivities(query, 0);
            } catch (RuntimeException unavailable) {
                continue;
            }
            for (ResolveInfo match : matches) {
                ActivityInfo info = match.activityInfo;
                if (!accessible(info) || (!tv && tvPackages.contains(info.packageName))) continue;
                ComponentName component = new ComponentName(info.packageName, info.name);
                String id = component.flattenToString();
                if (!seen.add(id)) continue;
                if (tv) tvPackages.add(info.packageName);
                Intent intent = new Intent(query).setComponent(component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                String label = info.packageName;
                Drawable icon = null;
                try {
                    CharSequence text = match.loadLabel(pm);
                    if (text != null && text.length() != 0) label = text.toString();
                    icon = match.loadIcon(pm);
                } catch (RuntimeException missingResource) {
                    // A broken icon must not remove the launch target.
                }
                apps.add(new TvApp(id, label, icon, false, tv, intent));
            }
        }
        Collator order = Collator.getInstance();
        Collections.sort(apps, (a, b) -> {
            if (a.leanback != b.leanback) return a.leanback ? -1 : 1;
            int byName = order.compare(a.label, b.label);
            return byName != 0 ? byName : a.id.compareTo(b.id);
        });
        addInputs(apps);
        return apps;
    }

    private boolean accessible(ActivityInfo info) {
        return accessible(info, false);
    }

    private boolean accessible(ActivityInfo info, boolean ownPackageAllowed) {
        return info != null && info.exported && info.enabled && info.applicationInfo.enabled
                && (ownPackageAllowed || !context.getPackageName().equals(info.packageName))
                && (info.permission == null ||
                    context.checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED);
    }

    private void addInputs(List<TvApp> apps) {
        addInput(apps, "sources", "Входы", null, new Intent("com.android.tv.action.VIEW_INPUTS"));
        List<TvInputInfo> inputs;
        try {
            TvInputManager manager = context.getSystemService(TvInputManager.class);
            if (manager == null) return;
            inputs = manager.getTvInputList();
        } catch (RuntimeException unavailable) {
            return;
        }
        for (TvInputInfo input : inputs) {
            try {
                if (!input.isPassthroughInput()) continue;
                CharSequence label = null;
                if (Build.VERSION.SDK_INT >= 24) {
                    if (input.isHidden(context)) continue;
                    label = input.loadCustomLabel(context);
                }
                if (label == null || label.length() == 0) label = input.loadLabel(context);
                if (label == null || label.length() == 0) continue;
                Uri uri = TvContract.buildChannelUriForPassthroughInput(input.getId());
                addInput(apps, input.getId(), label.toString(), input.loadIcon(context),
                        new Intent(Intent.ACTION_VIEW, uri));
            } catch (RuntimeException unavailable) {
                // Some OEMs expose inputs missing labels or with inaccessible settings.
            }
        }
    }

    private void addInput(List<TvApp> apps, String id, String label, Drawable icon, Intent intent) {
        int flags = PackageManager.MATCH_DEFAULT_ONLY;
        if (Build.VERSION.SDK_INT >= 24) flags |= PackageManager.MATCH_SYSTEM_ONLY;
        try {
            for (ResolveInfo match : pm.queryIntentActivities(intent, flags)) {
                ActivityInfo info = match.activityInfo;
                if (!accessible(info)) continue;
                if (Build.VERSION.SDK_INT < 24 && (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) continue;
                intent.setClassName(info.packageName, info.name);
                apps.add(new TvApp("input/" + id, label, icon, true, true, intent));
                break;
            }
        } catch (RuntimeException unavailable) {
            // No system input handler on this device.
        }
    }

    public List<Channel> channels() {
        if (Build.VERSION.SDK_INT < 26) return Collections.emptyList();
        return new PreviewChannels(context, this).read();
    }

    /** Null denotes an unavailable TV provider, an empty list means no resumable entries. */
    public List<ContinueWatching> continueWatching(WatchNextPeriod period) {
        if (Build.VERSION.SDK_INT < 26) return Collections.emptyList();
        return new WatchNext(context, this).read(period);
    }

    /** Resolve within the publisher package. Never fall through to a browser or chooser. */
    Intent resolve(String publisher, Uri uri) {
        return resolve(publisher, uri, false);
    }

    private Intent resolve(String publisher, Uri uri, boolean ownPackageAllowed) {
        Intent view = new Intent(Intent.ACTION_VIEW, uri).setPackage(publisher);
        try {
            for (ResolveInfo match : pm.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY)) {
                ActivityInfo info = match.activityInfo;
                if (accessible(info, ownPackageAllowed) && publisher.equals(info.packageName)) {
                    return view.setClassName(publisher, info.name);
                }
            }
        } catch (RuntimeException unavailable) {
            return null;
        }
        return null;
    }

    Intent publishedDestination(String owner, String raw, boolean ownPackageAllowed) {
        if (TextUtils.isEmpty(raw) || raw.length() > 4096) return null;
        try {
            Intent parsed = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME);
            if (!Intent.ACTION_VIEW.equals(parsed.getAction()) || parsed.getSelector() != null
                    || parsed.getPackage() != null && !owner.equals(parsed.getPackage())
                    || parsed.getComponent() != null && !owner.equals(parsed.getComponent().getPackageName()))
                return null;
            Uri data = parsed.getData();
            if (data == null || !data.isAbsolute()) return null;
            String scheme = data.getScheme();
            if ("file".equalsIgnoreCase(scheme) || "content".equalsIgnoreCase(scheme)
                    || "intent".equalsIgnoreCase(scheme) || "javascript".equalsIgnoreCase(scheme)
                    || "data".equalsIgnoreCase(scheme)) return null;
            // Rebuild the destination without publisher-supplied extras, components, flags or grants.
            return resolve(owner, data, ownPackageAllowed);
        } catch (URISyntaxException | RuntimeException invalid) {
            return null;
        }
    }

    String localPublisherImage(String owner, String raw) {
        if (raw == null || !raw.startsWith("content://")) return null;
        Uri uri = Uri.parse(raw);
        if (TextUtils.isEmpty(uri.getAuthority()) || uri.getUserInfo() != null) return null;
        try {
            ProviderInfo provider = pm.resolveContentProvider(uri.getAuthority(), 0);
            if (provider != null && provider.exported && owner.equals(provider.packageName)) return raw;
        } catch (RuntimeException unavailable) {
            return null;
        }
        return null;
    }

    CoverReference watchNextCover(String owner, String raw) {
        if (raw != null && raw.startsWith("content://"))
            return CoverReference.local(raw.length() <= 4096 ? localPublisherImage(owner, raw) : null);
        return CoverReference.network(owner, raw);
    }

    private Intent offer(ServiceLink service) {
        Uri target = Uri.parse(service.appUrl());
        for (String packageName : service.provider.packages) {
            Intent intent = resolve(packageName, target);
            if (intent == null && !service.appUrl().equals(service.webUrl)) {
                intent = resolve(packageName, Uri.parse(service.webUrl));
            }
            if (intent != null) return intent;
        }
        return null;
    }

    public boolean canOpenOffer(ServiceLink service) { return offer(service) != null; }

    public boolean openOffer(Activity activity, ServiceLink service) {
        return dispatch(activity, offer(service));
    }

    public boolean openProgram(Activity activity, Program program) {
        return dispatch(activity, program.intent);
    }

    public boolean resumeProgram(Activity activity, ContinueWatching program) {
        return dispatch(activity, new Intent(Intent.ACTION_VIEW, Uri.parse(program.link))
            .setClassName(program.packageName, program.activityName));
    }

    public boolean launchApp(Activity activity, TvApp app) {
        return dispatch(activity, app.intent);
    }

    private static boolean dispatch(Activity activity, Intent intent) {
        if (intent == null || activity.isFinishing() || activity.isDestroyed()) return false;
        try {
            activity.startActivity(new Intent(intent));
            return true;
        } catch (RuntimeException unavailable) {
            // E.g. uninstalled between query and launch. Orbit stays on the same item.
            return false;
        }
    }
}
