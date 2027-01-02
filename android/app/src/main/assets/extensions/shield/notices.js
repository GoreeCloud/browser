"use strict";
/*
 * Takes cookie notices, newsletter pop-ups and “open in our app” bars off a page. It runs inside the page and asks
 * nobody. Three rules: it never agrees to anything, it leaves everything alone that asks for money, a subscription
 * or a sign-in, and it only touches things that lie over the page.
 */
const Notices = {
  /** Well-known makers of notices: what they put over the page, and their button that says no. */
  known: [
    ["#onetrust-consent-sdk", "#onetrust-reject-all-handler, .ot-pc-refuse-all-handler"],
    ["#CybotCookiebotDialog, #CybotCookiebotDialogBodyUnderlay", "#CybotCookiebotDialogBodyButtonDecline, #CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll"],
    [".qc-cmp2-container, .qc-cmp-cleanslate", "#disagree-btn, button[mode=secondary][class*=reject]"],
    ["#didomi-host", "#didomi-notice-disagree-button, .didomi-continue-without-agreeing"],
    ["#usercentrics-root, #usercentrics-cmp-ui", "[data-testid=uc-deny-all-button], #deny, button.deny"],
    ["#truste-consent-track, .truste_overlay, .truste_box_overlay", "#truste-consent-required, .trustarc-declineall-btn"],
    [".fc-consent-root", ".fc-cta-do-not-consent"],
    [".cky-consent-container, .cky-overlay", ".cky-btn-reject"],
    [".cmplz-cookiebanner", ".cmplz-deny"],
    ["#BorlabsCookieBox, .brlbs-cmpnt-container", "[data-cookie-refuse], .brlbs-btn-accept-only-essential"],
    [".osano-cm-window", ".osano-cm-denyAll, .osano-cm-deny"],
    [".klaro .cookie-notice, .klaro .cookie-modal", ".cn-decline, .cm-btn-decline"],
    ["#iubenda-cs-banner", ".iubenda-cs-reject-btn"],
    ["#termly-code-snippet-support", "[data-tid=banner-decline]"],
    [".cookiefirst-root", "[data-cookiefirst-action=reject]"],
    ["#axeptio_overlay", "#axeptio_btn_dismiss"],
    ["#cmpbox, #cmpbox2, #cmpwrapper", "#cmpwelcomebtnno a, .cmpboxbtnno"],
    ["#tarteaucitronRoot", "#tarteaucitronAllDenied2, #tarteaucitronAllDenied"],
    ["#moove_gdpr_cookie_info_bar", ".moove-gdpr-infobar-reject-btn"],
    ["#cookie-law-info-bar, .cli-popupbar-overlay", "#cookie_action_close_header_reject, .cli_action_button[id*=reject]"],
    ["#cookie-notice", "#cn-refuse-cookie"],
    [".cc-window, .cc-banner", ".cc-deny, .cc-dismiss[aria-label*=deny i]"],
    ["#cc-main, #cc--main", "[data-cc=accept-necessary], [data-role=necessary]"],
    ["#hs-eu-cookie-confirmation, #hs-banner-parent", "#hs-eu-decline-button"],
    ["#shopify-pc__banner", "#shopify-pc__banner__btn-decline"],
    ["#ketch-consent-banner, #lanyard_root", "#ketch-banner-button-secondary"],
    ["#transcend-consent-manager", ""], ["#consent_blackbar", ""], ["#sp-cc", "#sp-cc-rejectall-link"],
    ["amp-consent, amp-story-consent", "[on*='.reject']"], ["#gdpr-cookie-message, #cookieConsent, #cookie-consent-banner", ""],
  ],
  /** The notice sits in a frame of its own there, and the copy of this part inside that frame answers it. */
  framed: "div[id^=sp_message_container_], .truste_popframe, #gdpr-consent-tool-wrapper, .fc-dialog-container iframe",
  nags: "#smartbanner, .smartbanner, .smart-banner, .smart-app-banner, .smartbanner-show > .smartbanner, #branch-banner-iframe, .branch-journeys-top, #PopupSignupForm_0, .mc-modal, .mc-modal-bg, .mc-banner, #privy-container .privy-popup-container, .sumome-react-wysiwyg-popup-container, #wisepops-root, .optinmonster-popup, .klaviyo-form[role=dialog], .formkit-overlay, .hustle-popup, .pum-overlay[data-popmake*=newsletter i]",

  no: /^(no,? )?(reject|decline|refuse|deny|disagree)( (all|cookies|all cookies|non[- ]essential( cookies)?|optional( cookies)?|additional cookies|tracking|everything|and close|& close|all & close))?$|^((use|accept|allow|only|continue with|keep) )?(only )?(the )?(strictly )?(necessary|essential|required|needed)( (cookies|only|cookies only))*$|^(continue|proceed) without (accepting|agreeing|consent(ing)?)$|^i (do not|don['’]t) (accept|agree|consent)$|^(do not|don['’]t) (accept|allow|consent)$|^opt out( of all)?$|^(alle(s)? )?(cookies )?(ablehnen|verweigern)$|^(alle )?(optionalen )?(cookies )?ablehnen$|^nur (die )?(notwendige|erforderliche|essenzielle|essentielle|technisch notwendige)n?( cookies)?( (akzeptieren|zulassen|verwenden|erlauben))?$|^(tout )?(refuser|rejeter)( tout| tous les cookies| les cookies)?$|^continuer sans accepter$|^(rechazar|denegar|no aceptar)( (todo|todas|las cookies|todas las cookies|cookies))*$|^solo (las )?(necesarias|cookies necesarias|esenciales)$|^(rifiuta|rifiuto|nega)( (tutto|tutti|i cookie|tutti i cookie|e chiudi))*$|^continua senza accettare$|^(solo|usa solo i) (cookie )?(necessari|tecnici)( cookie)?$|^(alles |alle cookies )?(weigeren|afwijzen)( alles)?$|^alleen (noodzakelijke?|functionele?)( cookies)?$|^(rejeitar|recusar)( (tudo|todos|cookies|todos os cookies))*$|^(odrzuć|odmów)( (wszystkie|wszystko|pliki cookie))*$|^(avvisa|neka)( alla| cookies| alla cookies)?$|^(endast|bara) nödvändiga( cookies| kakor)?$|^(afvis|kun nødvendige)( alle| cookies)*$|^(avvis|bare nødvendige)( alle| cookies| informasjonskapsler)*$|^(hylkää|vain välttämättömät)( kaikki| evästeet)*$|^(odmítnout|odmietnuť)( vše| všetko| vše cookies)?$|^(reddet|tümünü reddet)$|^(отклонить|отказаться)( все| всё)?$|^(拒否|すべて拒否|拒绝|全部拒绝|모두 거부)$/iu,
  yes: /^(yes,? )?(i )?(accept|agree|allow|consent|understand|got it|okay|ok)\b|^(alle(s)? )?(cookies )?(akzeptieren|zustimmen|erlauben|annehmen)|^(ich )?(stimme zu|verstanden|einverstanden)|^(tout |j['’])?(accepte|accepter|autoriser|compris)|^(aceptar|acepto|permitir|entendido|de acuerdo)|^(accetta|accetto|consenti|ho capito)|^(accepteren|akkoord|toestaan|alles accepteren|alle cookies accepteren)|^(aceitar|aceito|concordo)|^(akceptuj|zaakceptuj|zgadzam)|^(godkänn|acceptera|tillåt)|^(accepter|tillad|godta|hyväksy|přijmout|prijať|kabul|принять|同意|接受|동의)/iu,
  about: /cookie|cookies|kakor|eväste|informasjonskaps|soubory|куки|クッキー|쿠키|gdpr|(data|privacy) (preferences|choices)|trackers?\b|tracking technolog/iu,
  /** Money, a subscription or a sign-in. That is between the website and its reader, so it stays. */
  paid: /subscri(be|bers?|ption) (to|for|only|required|now to)|(already|existing) (a )?(subscriber|member)|(continue|keep|finish) reading|free articles?|articles? (left|remaining)|(log|sign) ?in to (read|continue|view|unlock)|unlock (this|the|full|unlimited)|paywall|premium (content|article|member)|become a (member|subscriber)|(per|a|\/) ?(month|week|year)|abonn(é|ez|ieren|ement|ent|eer)|pur[- ]abo|werbefrei|suscr[ií]b|abbonat|assine|(\$|€|£|¥) ?\d|\d ?(€|kr|zł|chf|eur|usd)\b/iu,
  letter: /newsletter|sign up (for|to)|join (our|the) (mailing )?list|(subscribe|sign up)[^.]{0,60}(e-?mail|inbox|updates|news|offers)|\d+ ?% off|get (our )?(updates|emails)|stay in the loop|nichts (mehr )?verpassen|inscrivez-vous|bolet[ií]n/iu,
  inApp: /(open|view|use|get|continue|better|read|see)( this)?( page| post)?( in| on| with)? (the|our)( [\w.]+)? app\b|(download|install|get) (the|our) ([\w.]+ )?app\b|(faster|better) in the app/iu,
  away: /^(x|×|✕|✖|╳|close|dismiss|no,? thanks?( you)?|not now|maybe later|later|skip|no|schließen|nein danke|fermer|non merci|cerrar|no gracias|chiudi|no grazie|sluiten|nee bedankt|fechar|continue (in|to|on) (the )?(browser|site|website|web|mobile site))$/iu,

  tidy: text => (text || "").replace(/\s+/g, " ").trim().replace(/[\s.!›»→]+$/u, ""),
};

/** Works on one page or one frame. [how] is { refuse, others, hide } and [tell] asks the page around this frame to hide it. */
function settle(how, tell = () => {}) {
  const N = Notices, view = window, inFrame = view !== view.top, seen = new WeakSet(), began = Date.now();
  const roots = el => [el, el.shadowRoot || (typeof el.openOrClosedShadowRoot === "object" ? el.openOrClosedShadowRoot : null)].filter(Boolean);
  const all = (from, what) => { try { return what ? [...from.querySelectorAll(what)] : []; } catch { return []; } };
  const deep = (el, what) => roots(el).flatMap(r => all(r, what)).concat(all(el, "*").filter(n => n.shadowRoot).flatMap(n => all(n.shadowRoot, what)));
  const words = el => N.tidy(el.innerText || el.value || el.textContent || el.getAttribute?.("aria-label") || "");
  /** The same without asking for the layout, for the thousands of links a page can have. */
  const quick = el => (el.textContent || "").length > 80 ? "" : N.tidy(el.textContent || el.value || el.getAttribute?.("aria-label") || "");
  /** Buttons and links that were looked at before and said nothing of interest, with the length of what they said. */
  const dull = new WeakMap(), fresh = () => all(document, press).filter(b => dull.get(b) !== (b.textContent || "").length);
  const shown = el => { const b = el.getBoundingClientRect(); return b.width > 1 && b.height > 1 && view.getComputedStyle(el).visibility !== "hidden" && view.getComputedStyle(el).display !== "none"; };
  const style = (el, name, value) => el.style?.setProperty(name, value, "important");
  const press = "button, a, [role=button], input[type=button], input[type=submit], [onclick]";
  const paid = el => N.paid.test((el.innerText || el.textContent || "").slice(0, 6000));

  /** The part of a page that lies over the rest and holds [el], or null. */
  function over(el) {
    let found = null;
    for (let n = el; n && n !== document.body && n !== document.documentElement; n = n.parentElement || (n.getRootNode() instanceof ShadowRoot ? n.getRootNode().host : null)) {
      const s = view.getComputedStyle(n);
      if (s.position === "fixed" || s.position === "sticky" || /^(alert)?dialog$/.test(n.getAttribute("role") || "") || n.localName === "dialog" || (s.position === "absolute" && Number(s.zIndex) > 99)) found = n;
    }
    // The page itself, or its own menu bar, can be fixed too. That is no notice.
    return found && !/^(header|nav)$/.test(found.localName) && !found.querySelector("main, article, nav, [role=navigation], [role=search]") && (found.innerText || "").length < 6000 ? found : null;
  }

  /** A notice often stops the page from scrolling. That ends with it, unless something else still lies over the page. */
  function free() {
    const top = document.elementFromPoint(view.innerWidth / 2, view.innerHeight / 2), still = top && over(top);
    if (still && shown(still)) { const b = still.getBoundingClientRect(); if (b.width * b.height > view.innerWidth * view.innerHeight * .3) return; }
    for (const el of [document.documentElement, document.body]) {
      if (!el) continue;
      const s = view.getComputedStyle(el);
      if (/hidden|clip/.test(s.overflowY)) style(el, "overflow", "visible");
      if (s.position === "fixed") style(el, "position", "static");
    }
  }
  function hide(el) { if (el.isConnected) style(el, "display", "none"); free(); setTimeout(free, 900); }

  /** Says no with [button], or hides the notice. Nothing is ever agreed to. */
  function end(el, button) {
    if (!button || !how.refuse) return hide(el);
    button.click();
    setTimeout(() => { if (el.isConnected && shown(el)) hide(el); else free(); }, 700);
  }

  function makers() {
    for (const [what, no] of N.known) for (const el of all(document, what)) {
      if (seen.has(el)) continue;
      const parts = [el, ...deep(el, "*")];
      if (!parts.some(shown)) continue;
      if (paid(el)) { seen.add(el); continue; }
      seen.add(el);
      // Out of sight at once. The button that says no may take a moment to appear.
      style(el, "opacity", "0"); style(el, "pointer-events", "none");
      let tries = 0;
      const look = () => {
        const button = deep(el, no).concat(all(document, no)).find(Boolean) || deep(el, press).find(b => N.no.test(words(b)));
        if (button || !how.refuse || ++tries > 12) {
          if (paid(el)) { el.style.removeProperty("opacity"); el.style.removeProperty("pointer-events"); return; }
          end(el, button);
        } else setTimeout(look, 150);
      };
      look();
    }
  }

  function strangers() {
    for (const b of fresh()) {
      const say = quick(b);
      if (!say || say.length > 60 || !(N.no.test(say) || N.yes.test(say) || N.inApp.test(say))) { dull.set(b, (b.textContent || "").length); continue; }
      if (!(N.no.test(say) || N.yes.test(say))) continue;
      const el = over(b);
      if (!el || seen.has(el) || !shown(el)) continue;
      const text = el.innerText || "";
      if (!N.about.test(text) || paid(el) || el.querySelector("input[type=password], input[type=email], input[type=tel], textarea")) continue;
      seen.add(el);
      const no = all(el, press).find(x => N.no.test(words(x)));
      end(el, no);
    }
  }

  function frames() {
    if (!inFrame) return;
    const buttons = all(document, press).filter(shown), no = buttons.find(b => N.no.test(words(b))), yes = buttons.some(b => N.yes.test(words(b)));
    if (!(no || yes) || seen.has(document.body) || !N.about.test(document.body?.innerText || "") || paid(document.body) || document.querySelector("input[type=password], input[type=email]")) return;
    seen.add(document.body);
    if (no && how.refuse) { no.click(); setTimeout(() => tell("hide"), 1200); } else tell("hide");
  }
  /** Google asks on a page of its own before it shows anything else. */
  function asked() {
    if (inFrame || !/^consent\.(google|youtube)\./.test(location.hostname) || seen.has(document.body) || !how.refuse) return;
    const no = all(document, press).find(b => N.no.test(words(b)));
    if (no) { seen.add(document.body); no.click(); }
  }

  function others() {
    if (!how.others || inFrame) return;
    for (const el of all(document, N.nags)) if (!seen.has(el) && shown(el)) { seen.add(el); if (!paid(el)) hide(el); }
    for (const input of all(document, "input[type=email], input[name*=email i]")) {
      const el = over(input);
      if (!el || seen.has(el) || !shown(el) || el.querySelector("input[type=password]")) continue;
      if (!N.letter.test(el.innerText || "") || paid(el)) continue;
      seen.add(el); shut(el);
    }
    for (const b of fresh()) {
      if (!N.inApp.test(quick(b))) continue;
      const el = over(b);
      if (!el || seen.has(el) || !shown(el) || (el.innerText || "").length > 400 || paid(el)) continue;
      seen.add(el); shut(el);
    }
  }
  function shut(el) {
    const x = all(el, press + ", [aria-label]").find(b => N.away.test(words(b)) || N.away.test(N.tidy(b.getAttribute("aria-label"))) || /^close\b/i.test(b.getAttribute("aria-label") || ""));
    x?.click();
    setTimeout(() => { if (el.isConnected && shown(el)) hide(el); else free(); }, x ? 500 : 0);
  }

  let due = 0, last = 0;
  const run = () => { due = 0; last = Date.now(); if (!document.body) return; if (how.hide) { makers(); strangers(); frames(); asked(); } others(); };
  const soon = () => { due ||= setTimeout(run, Math.max(60, (Date.now() - began > 30_000 ? 1500 : 250) - (Date.now() - last))); };
  const watch = new MutationObserver(soon);
  watch.observe(document, { childList: true, subtree: true });
  document.addEventListener("DOMContentLoaded", soon); view.addEventListener("load", soon);
  // Late guests come while someone scrolls. After three minutes a page is left in peace.
  setTimeout(() => { run(); watch.disconnect(); }, 180_000);
  soon();
  return { hideFramed: () => all(document, N.framed).forEach(el => { if (!paid(el)) hide(el); }) };
}

if (typeof module !== "undefined") module.exports = { Notices };
else if (typeof browser !== "undefined" && /html/i.test(document.contentType)) {
  // Protection knows what someone chose for the site on screen. Without an answer nothing happens.
  browser.runtime.sendMessage({ type: "notices" }).then(how => {
    if (!how) return;
    const work = settle(how, what => browser.runtime.sendMessage({ type: "framed", what }));
    browser.runtime.onMessage.addListener(m => { if (m?.type === "hideFramed") work.hideFramed(); });
  }, () => {});
}
