/**
 * XtreamGO — 100% Hindi Localization Dictionary (India / भारत)
 * Centralized UI copy for both Viewer OTT Platform and Secret /admin CMS.
 * Note: Notifications module and third-party OTT platform rails are intentionally excluded.
 */

export const hi = {
  app: {
    name: "XtreamGO",
    region: "भारत",
    currencySymbol: "₹",
    tagline: "फ़िल्में, शॉर्ट ड्रामा, एनीमे और लाइव टीवी — एक जगह"
  },
  nav: {
    home: "होम",
    movies: "फ़िल्में",
    anime: "एनीमे",
    shortDramas: "शॉर्ट ड्रामा",
    liveTv: "लाइव टीवी",
    downloads: "डाउनलोड",
    myList: "मेरी सूची",
    profile: "प्रोफ़ाइल",
    search: "खोजें"
  },
  common: {
    watchNow: "अभी देखें",
    playOffline: "ऑफ़लाइन चलाएँ",
    streamingOnly: "केवल स्ट्रीमिंग",
    reload: "पुनः लोड करें",
    retry: "फिर प्रयास करें",
    save: "सहेजें",
    cancel: "रद्द करें",
    delete: "हटाएँ",
    edit: "संपादित करें",
    signIn: "साइन इन",
    signOut: "साइन आउट",
    forgotPassword: "पासवर्ड भूल गए?",
    backToHome: "होम पर वापस जाएं",
    castTitle: "सभी कलाकार और किरदार",
    director: "निर्देशक",
    language: "भाषा",
    noResults: "कोई परिणाम नहीं मिला।"
  },
  ratings: {
    U: "U (सभी के लिए)",
    UA7: "U/A 7+",
    UA13: "U/A 13+",
    UA16: "U/A 16+",
    A: "A (18+ वयस्क)"
  },
  auth: {
    emailLabel: "ईमेल पता",
    passwordLabel: "पासवर्ड",
    googleSignIn: "Google से साइन इन करें",
    guestMode: "गेस्ट के रूप में देखें",
    resetSent: "पासवर्ड रीसेट लिंक आपके ईमेल पर भेज दिया गया है।",
    accessDeniedTitle: "403 • अनुमति नहीं है",
    accessDeniedMessage: "आपको इस पृष्ठ को देखने की अनुमति नहीं है। केवल अधिकृत एडमिन खाता इस पैनल तक पहुँच सकता है।"
  },
  downloads: {
    title: "डाउनलोड प्रबंधक",
    empty: "अभी तक कोई ऑफ़लाइन डाउनलोड नहीं है।",
    webNotice: "ब्राउज़र पर केवल डायरेक्ट/लाइसेंस प्राप्त संपत्तियों को स्थानीय कैश किया जा सकता है; एम्बेडेड स्ट्रीम केवल ऑनलाइन चलती हैं।"
  },
  admin: {
    title: "XtreamGO एडमिन पैनल",
    subtitle: "कंटेंट, स्ट्रीमिंग लिंक, लाइव टीवी और उपयोग आँकड़े",
    tabs: {
      dashboard: "डैशबोर्ड व ₹ राजस्व",
      content: "कंटेंट प्रबंधन",
      liveTv: "लाइव टीवी चैनल",
      categories: "श्रेणियाँ व हीरो बैनर",
      users: "उपयोगकर्ता व प्रोफ़ाइल",
      plans: "प्लान, कूपन व बिलिंग",
      downloads: "डाउनलोड व उपयोग आँकड़े",
      settings: "ऐप सेटिंग्स",
      auditLog: "ऑडिट लॉग"
    },
    metrics: {
      totalMovies: "कुल फ़िल्में",
      totalDramas: "शॉर्ट ड्रामा",
      totalLiveChannels: "लाइव टीवी चैनल",
      activeUsers: "सक्रिय उपयोगकर्ता",
      monthlyRevenue: "मासिक राजस्व (₹)",
      downloadsCount: "कुल डाउनलोड"
    }
  }
} as const;

export type HindiMessages = typeof hi;
