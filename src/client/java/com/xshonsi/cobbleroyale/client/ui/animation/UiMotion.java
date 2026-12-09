package com.xshonsi.cobbleroyale.client.ui.animation;

/**
 * Centralized wall-clock motion engine for Casinomon Royale 2D interfaces.
 * All transitions are driven by monotonic elapsed time (milliseconds), completely
 * independent of client FPS and completely decoupled from server outcomes.
 */
public final class UiMotion {
    private boolean reducedMotion;
    private long lastFrameNanos;
    private float dtSeconds;
    private float elapsedSeconds;

    // Interactive tactile channels
    private float leverPullProgress;
    private boolean leverPulling;
    private float modalAlpha;
    private float bannerPulse;
    private float cardDealClock;
    private int lastDealerCardCount;
    private int lastOwnCardCount;
    private boolean lastHiddenDealerCard;
    private float dealerFlipClock;

    public UiMotion() {
        this.lastFrameNanos = System.nanoTime();
    }

    public void setReducedMotion(boolean reducedMotion) {
        this.reducedMotion = reducedMotion;
        if (reducedMotion) {
            leverPullProgress = 0.0F;
            leverPulling = false;
            cardDealClock = 1.0F;
            dealerFlipClock = 1.0F;
        }
    }

    public boolean isReducedMotion() {
        return reducedMotion;
    }

    /** Advance monotonic time once per rendered frame. Clamps dt to prevent huge jumps after pauses. */
    public void beginFrame(long nowNanos) {
        long delta = Math.max(0L, nowNanos - lastFrameNanos);
        lastFrameNanos = nowNanos;
        dtSeconds = Math.min(0.10F, delta / 1_000_000_000.0F);
        elapsedSeconds += dtSeconds;

        if (reducedMotion) {
            leverPullProgress = 0.0F;
            leverPulling = false;
            cardDealClock = 1.0F;
            dealerFlipClock = 1.0F;
            bannerPulse = 0.0F;
            return;
        }

        // Physical lever pull-down & spring-back (~420 ms)
        if (leverPulling) {
            leverPullProgress = Math.min(1.0F, leverPullProgress + dtSeconds * 6.5F);
            if (leverPullProgress >= 1.0F) {
                leverPulling = false;
            }
        } else if (leverPullProgress > 0.0F) {
            leverPullProgress = Math.max(0.0F, leverPullProgress - dtSeconds * 3.8F);
        }

        if (cardDealClock < 1.0F) {
            cardDealClock = Math.min(1.0F, cardDealClock + dtSeconds * 3.4F);
        }
        if (dealerFlipClock < 1.0F) {
            dealerFlipClock = Math.min(1.0F, dealerFlipClock + dtSeconds * 3.6F);
        }
        if (bannerPulse > 0.0F) {
            bannerPulse = Math.max(0.0F, bannerPulse - dtSeconds * 1.4F);
        }
    }

    public void updateModal(boolean open) {
        if (reducedMotion) {
            modalAlpha = open ? 1.0F : 0.0F;
            return;
        }
        float target = open ? 1.0F : 0.0F;
        float speed = 9.0F * dtSeconds;
        modalAlpha = approach(modalAlpha, target, speed);
    }

    public void triggerLeverPull() {
        if (!reducedMotion) {
            leverPulling = true;
            leverPullProgress = Math.max(leverPullProgress, 0.12F);
        }
    }

    public void triggerBannerPulse() {
        if (!reducedMotion) {
            bannerPulse = 1.0F;
        }
    }

    /** Detects newly dealt or revealed cards from authoritative server snapshots. */
    public void observeCards(int dealerOrSharedCount, int ownCount, boolean hiddenDealerCard) {
        if (dealerOrSharedCount > lastDealerCardCount || ownCount > lastOwnCardCount) {
            cardDealClock = reducedMotion ? 1.0F : 0.0F;
        }
        if (lastHiddenDealerCard && !hiddenDealerCard && dealerOrSharedCount >= 2) {
            dealerFlipClock = reducedMotion ? 1.0F : 0.0F;
        }
        lastDealerCardCount = dealerOrSharedCount;
        lastOwnCardCount = ownCount;
        lastHiddenDealerCard = hiddenDealerCard;
    }

    public void resetCardCounters() {
        lastDealerCardCount = 0;
        lastOwnCardCount = 0;
        lastHiddenDealerCard = false;
        cardDealClock = 1.0F;
        dealerFlipClock = 1.0F;
    }

    public float dt() {
        return dtSeconds;
    }

    public float elapsedSeconds() {
        return elapsedSeconds;
    }

    public float leverPull() {
        return easeOutCubic(leverPullProgress);
    }

    public float modalAlpha() {
        return easeInOut(modalAlpha);
    }

    public float bannerGlow() {
        return easeOutCubic(bannerPulse);
    }

    /** Returns slide progress [0..1] for the newest dealt card at index (staggered slightly). */
    public float cardDealProgress(int index) {
        if (reducedMotion || cardDealClock >= 1.0F) {
            return 1.0F;
        }
        float staggered = Math.clamp((cardDealClock - index * 0.07F) / 0.72F, 0.0F, 1.0F);
        return easeOutCubic(staggered);
    }

    /** Returns horizontal flip scale [0.15..1.0] when the dealer's hole card is revealed. */
    public float dealerRevealScale() {
        if (reducedMotion || dealerFlipClock >= 1.0F) {
            return 1.0F;
        }
        float t = easeInOut(dealerFlipClock);
        return Math.max(0.15F, Math.abs(t * 2.0F - 1.0F));
    }

    /** Discreet slow pulse [0..1] for turn indicators and marquee lamps. */
    public float gentlePulse(float hz) {
        if (reducedMotion) {
            return 0.5F;
        }
        return 0.5F + 0.5F * (float) Math.sin(elapsedSeconds * hz * Math.PI * 2.0);
    }

    public static float approach(float current, float target, float maxDelta) {
        if (Math.abs(target - current) <= maxDelta) {
            return target;
        }
        return current + Math.signum(target - current) * maxDelta;
    }

    public static float easeOutCubic(float t) {
        float x = Math.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    public static float easeInOut(float t) {
        float x = Math.clamp(t, 0.0F, 1.0F);
        return x < 0.5F
                ? 4.0F * x * x * x
                : 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 3.0) * 0.5F;
    }

    public static float easeOutBack(float t) {
        float x = Math.clamp(t, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return 1.0F + c3 * (float) Math.pow(x - 1.0F, 3.0) + c1 * (float) Math.pow(x - 1.0F, 2.0);
    }
}
