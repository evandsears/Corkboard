import React, { useEffect, useState } from 'react';
import { Sparkles, HelpCircle, Smartphone, Globe } from 'lucide-react';
import { Capacitor } from '@capacitor/core';
import { AdMob, BannerAdSize, BannerAdPosition } from '@capacitor-community/admob';

interface AdBannerProps {
  slot?: string;
  client?: string;
  format?: 'auto' | 'fluid' | 'rectangle';
  responsive?: boolean;
}

/**
 * AdBanner - Dual Google AdSense (Web) and Google AdMob (Mobile) Prepped Component
 * 
 * Automatically detects whether the application is running as a Native Mobile app 
 * (via Capacitor/Android/iOS) or a Web application:
 * 
 * 1. ON WEB:
 *    - To activate live AdSense ads, define VITE_AD_CLIENT and VITE_AD_SLOT in environment variables.
 *    - Otherwise, a gorgeous placeholder & Premium prompt are displayed.
 * 
 * 2. ON NATIVE MOBILE (Android/iOS):
 *    - Intelligently loads a high-performance native Google AdMob Banner using the Capacitor AdMob SDK.
 *    - Uses VITE_ADMOB_BANNER_ID if defined; otherwise, gracefully falls back to Google's official 
 *      safe demo/testing ad unit so the banner works instantly in testing.
 */
export function AdBanner({ 
  slot = (import.meta as any).env?.VITE_AD_SLOT || '', 
  client = (import.meta as any).env?.VITE_AD_CLIENT || '', 
  format = 'auto', 
  responsive = true 
}: AdBannerProps) {
  const [hasAdError, setHasAdError] = useState(false);
  const [showPremiumTip, setShowPremiumTip] = useState(false);
  
  // Safely detect if running on native mobile device (Android/iOS)
  const [isNative] = useState(() => {
    try {
      return Capacitor.isNativePlatform();
    } catch {
      return false;
    }
  });

  // Mobile Google AdMob Controller
  useEffect(() => {
    if (isNative) {
      let isMounted = true;
      
      const initAdMob = async () => {
        try {
          // Initialize AdMob SDK
          await AdMob.initialize({});
          
          if (!isMounted) return;

          // Retrieve custom banner ID or fallback to live AdMob banner unit ID
          const bannerId = (import.meta as any).env?.VITE_ADMOB_BANNER_ID || 'ca-app-pub-5109081999190590/8057993575';
          const isTestBanner = bannerId === 'ca-app-pub-3940256099942544/6300978111';

          // Display native bottom banner 
          await AdMob.showBanner({
            adId: bannerId,
            adSize: BannerAdSize.BANNER,
            position: BannerAdPosition.BOTTOM_CENTER,
            margin: 0,
            isTesting: isTestBanner,
          });
          
          console.log(`[AdMob] Banner loaded successfully. Unit ID: ${bannerId} (Test Mode: ${isTestBanner})`);
        } catch (error) {
          console.error('[AdMob] Banner load or initialization failed:', error);
          setHasAdError(true);
        }
      };

      initAdMob();

      // Clean up banner overlay when component unmounts
      return () => {
        isMounted = false;
        try {
          AdMob.removeBanner();
        } catch (err) {
          console.error('[AdMob] Error removing banner on cleanup:', err);
        }
      };
    }
  }, [isNative]);

  // Web Google AdSense Controller
  useEffect(() => {
    if (!isNative && client && slot) {
      try {
        const scriptId = 'google-adsense-script';
        let script = document.getElementById(scriptId) as HTMLScriptElement;
        if (!script) {
          script = document.createElement('script');
          script.id = scriptId;
          script.src = `https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=${client}`;
          script.async = true;
          script.crossOrigin = 'anonymous';
          document.head.appendChild(script);
        }

        // Initialize AdSense layout
        // @ts-ignore
        const adsbygoogle = window.adsbygoogle || [];
        adsbygoogle.push({});
      } catch (e) {
        console.error('Google AdSense initialization failed:', e);
        setHasAdError(true);
      }
    }
  }, [isNative, client, slot]);

  // If on Native Mobile, the ad displays perfectly as a native overlay at the bottom.
  // We return a small helper visual notice on web previews so the user knows native ads are ready!
  if (isNative) {
    return (
      <div className="w-full text-center py-2 px-4 bg-md-sys-color-surface-variant/20 rounded-xl border border-md-sys-color-surface-variant/40 mt-1 mb-6 text-xs text-md-sys-color-on-surface-variant/80 flex items-center justify-center gap-2">
        <Smartphone size={14} className="animate-pulse text-md-sys-color-primary" />
        <span>Native Google AdMob active (Overlaying at bottom of screen)</span>
      </div>
    );
  }

  // Web state: hide placeholder cleanly when no AdSense credentials are configured
  const showPlaceholder = !client || !slot || hasAdError;

  if (showPlaceholder) {
    return null;
  }

  // Web rendering code if credentials exist
  return (
    <div className="w-full flex flex-col items-center gap-1.5 mb-6 animate-in fade-in duration-300">
      <div className="w-full text-left">
        <span className="text-[9px] font-mono tracking-wider text-md-sys-color-on-surface-variant/65 uppercase font-bold block select-none">
          Sponsored / Advertisement (Web AdSense)
        </span>
      </div>
      <div className="w-full bg-md-sys-color-surface border border-md-sys-color-surface-variant/30 rounded-2xl overflow-hidden shadow-sm flex items-center justify-center min-h-[90px] sm:min-h-[100px] p-2">
        {/* Google AdSense element */}
        <ins 
          className="adsbygoogle"
          style={{ display: 'block', width: '100%' }}
          data-ad-client={client}
          data-ad-slot={slot}
          data-ad-format={format}
          data-full-width-responsive={responsive ? "true" : "false"}
        />
      </div>
    </div>
  );
}
