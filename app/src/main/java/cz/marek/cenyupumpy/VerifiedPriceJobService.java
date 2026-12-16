package cz.marek.cenyupumpy;

import android.app.job.JobParameters;
import android.app.job.JobService;

/**
 * Úloha na pozadí pro upozornění na ověření ceny (v0.10.21):
 * JobScheduler ji spouští zhruba každých 6 hodin při připojení
 * k síti (plánuje VerifiedPriceNotifier, jen při zapnutém
 * přepínači a Komunitních cenách). Samotná kontrola běží
 * ve vlákně, aby neblokovala hlavní vlákno služby.
 */
public class VerifiedPriceJobService extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            VerifiedPriceNotifier.checkNow(getApplicationContext());
            jobFinished(params, false);
        }).start();
        return true; // práce běží ve vlákně
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Systém úlohu zastavil (např. ztráta sítě) – zkusit
        // znovu později; periodický plán běží dál tak jako tak.
        return true;
    }
}
