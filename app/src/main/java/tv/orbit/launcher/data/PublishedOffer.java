package tv.orbit.launcher.data;

import android.media.tv.TvContract.PreviewPrograms;
import java.util.List;
import tv.orbit.launcher.domain.ServiceLink;

/** Snapshot of what the publisher reported for one exact title. No account or playback checks. */
public final class PublishedOffer {
    private PublishedOffer() {}

    public static String label(List<Channel> channels, ServiceLink link) {
        if (channels == null || link == null) return null;
        String appUrl = link.appUrl();
        String result = null;
        for (Channel channel : channels) {
            if (!link.provider.matchesPackage(channel.packageName)) continue;
            for (Program program : channel.programs) {
                if (!channel.packageName.equals(program.packageName)) continue;
                if (!link.webUrl.equals(program.destination) && !appUrl.equals(program.destination)) continue;
                String label = describe(program.availability);
                if (label == null || result != null && !result.equals(label)) return null;
                result = label;
            }
        }
        return result;
    }

    private static String describe(Integer status) {
        if (status == null) return null;
        switch (status) {
            case PreviewPrograms.AVAILABILITY_AVAILABLE: return "Сервис отметил доступ";
            case PreviewPrograms.AVAILABILITY_FREE_WITH_SUBSCRIPTION: return "По подписке";
            case PreviewPrograms.AVAILABILITY_PAID_CONTENT: return "Покупка или аренда";
            // AndroidX TvContractCompat.PreviewPrograms extends the platform values.
            case 3: return "Сервис отметил покупку";
            case 4: return "Бесплатно";
            case 5: return "Бесплатно с рекламой";
            default: return null;
        }
    }
}
