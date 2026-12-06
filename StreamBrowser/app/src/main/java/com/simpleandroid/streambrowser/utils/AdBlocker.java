package com.simpleandroid.streambrowser.utils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import com.simpleandroid.streambrowser.blocklist.DomainSet;

/**
 * A small built-in ad blocker: tells if an address belongs to a known advertising or tracking server.
 * <p>
 * It only looks at the host name. An entry blocks the host itself and all of its subdomains
 * ("doubleclick.net" also blocks "ad.doubleclick.net"), but never a host that only looks similar
 * ("notdoubleclick.net"). The list is short on purpose and not complete: it holds the big ad networks and the
 * networks behind the pop-ups and pop-unders that are common on streaming sites. Add a line to
 * {@link #BLOCKED_DOMAINS} to block more. Do not add domains that also serve content people want to see
 * (video or image CDNs, tag managers, player SDKs): blocking those breaks pages.
 * <p>
 * On top of the built-in list there are the lists the user added (see BlocklistManager). They are handed over
 * with {@link #setCustomDomains} and are checked the same way. They can be long and are not curated, so some
 * callers ask for the built-in list only (the {@code ...BuiltIn...} methods).
 * <p>
 * Plain Java (no Android classes) so it can be unit tested on the JVM.
 */
public class AdBlocker {

    private static final Set<String> BLOCKED_DOMAINS = new HashSet<>(Arrays.asList(

            //Google
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "2mdn.net",
            "google-analytics.com",

            //big ad exchanges and networks
            "amazon-adsystem.com",
            "an.facebook.com",
            "adnxs.com",
            "adnxs-simple.com",
            "adsrvr.org",
            "criteo.com",
            "criteo.net",
            "rubiconproject.com",
            "pubmatic.com",
            "openx.net",
            "casalemedia.com",
            "indexww.com",
            "sovrn.com",
            "lijit.com",
            "media.net",
            "smartadserver.com",
            "sascdn.com",
            "adform.net",
            "serving-sys.com",
            "teads.tv",
            "yieldmo.com",
            "triplelift.com",
            "sharethrough.com",
            "conversantmedia.com",
            "dotomi.com",
            "bidswitch.net",
            "contextweb.com",
            "advertising.com",
            "adtechus.com",
            "adtech.de",
            "mathtag.com",
            "33across.com",
            "gumgum.com",
            "districtm.io",
            "adition.com",
            "adroll.com",
            "rfihub.com",
            "everesttech.net",
            "yieldlab.net",
            "improvedigital.com",
            "undertone.com",
            "adblade.com",
            "mookie1.com",
            "adsymptotic.com",
            "ads-twitter.com",
            "ads.linkedin.com",
            "analytics.tiktok.com",

            //native ad and "recommended for you" widgets
            "taboola.com",
            "taboolasyndication.com",
            "outbrain.com",
            "outbrainimg.com",
            "revcontent.com",
            "mgid.com",
            "adskeeper.com",
            "zemanta.com",
            "disqusads.com",

            //pop-ups, pop-unders and click-overlay networks (very common on streaming sites)
            "popads.net",
            "popcash.net",
            "popmyads.com",
            "propellerads.com",
            "propellerclick.com",
            "onclickads.net",
            "exoclick.com",
            "exosrv.com",
            "exdynsrv.com",
            "magsrv.com",
            "realsrv.com",
            "juicyads.com",
            "trafficjunky.com",
            "trafficfactory.biz",
            "trafficstars.com",
            "clickadu.com",
            "hilltopads.net",
            "hilltopads.com",
            "plugrush.com",
            "adcash.com",
            "a-ads.com",
            "admaven.com",
            "ad-maven.com",
            "adsterra.com",
            "bidvertiser.com",
            "adsco.re",
            "oclasrv.com",
            "mnaspm.com",
            "wpadmngr.com",
            "ero-advertising.com",
            "ad4game.com",
            "betteradsystem.com",
            "adspyglass.com",
            "tsyndicate.com",

            //measurement, verification and audience tracking
            "scorecardresearch.com",
            "quantserve.com",
            "moatads.com",
            "adsafeprotected.com",
            "doubleverify.com",
            "imrworldwide.com",
            "crwdcntrl.net",
            "bluekai.com",
            "demdex.net",
            "krxd.net",
            "tapad.com",
            "rlcdn.com",
            "exelator.com",
            "eyeota.net",
            "agkn.com",
            "liadm.com",
            "id5-sync.com",
            "tynt.com",
            "hotjar.com",
            "mouseflow.com",
            "crazyegg.com"
    ));

    /** The host names of the lists the user added. Replaced as a whole, never changed. */
    private static volatile DomainSet customDomains = DomainSet.EMPTY;

    public static void setCustomDomains(DomainSet domains) {
        customDomains = domains != null ? domains : DomainSet.EMPTY;
    }

    /** True for a web address (http or https) whose host is on the built-in list or on a list of the user. */
    public static boolean isBlockedUrl(String url) {
        if (!UrlUtils.isWebUrl(url)) return false;
        return isBlockedHost(UrlUtils.getHostFromURL(url));
    }

    /** Like {@link #isBlockedUrl}, but only the built-in list counts. */
    public static boolean isBuiltInBlockedUrl(String url) {
        if (!UrlUtils.isWebUrl(url)) return false;
        return isBuiltInBlockedHost(UrlUtils.getHostFromURL(url));
    }

    /** True if the host, or a parent domain of it (but never a bare top-level domain), is on a list. */
    public static boolean isBlockedHost(String host) {
        return isBlockedHost(host, customDomains);
    }

    /** Like {@link #isBlockedHost}, but only the built-in list counts. */
    public static boolean isBuiltInBlockedHost(String host) {
        return isBlockedHost(host, DomainSet.EMPTY);
    }

    private static boolean isBlockedHost(String host, DomainSet custom) {
        if (host == null || host.isEmpty()) return false;

        String candidate = host.toLowerCase(Locale.ROOT);
        if (candidate.endsWith(".")) candidate = candidate.substring(0, candidate.length() - 1); //"example.com."

        while (true) {
            if (BLOCKED_DOMAINS.contains(candidate) || custom.contains(candidate)) return true;

            //remove the first label: "a.b.example.com" -> "b.example.com" -> "example.com"; stop before the last label
            int dot = candidate.indexOf('.');
            if (dot < 0 || candidate.indexOf('.', dot + 1) < 0) return false;
            candidate = candidate.substring(dot + 1);
        }
    }

}
