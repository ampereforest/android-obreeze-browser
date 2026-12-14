/* ==========================================================================
 * OBreeze Browser — ColorOS 17 (COUI) Mobile Revamp for chrome://extensions
 * Strictly event-driven (MutationObserver + initial rAF, ZERO polling).
 * 100% Trusted Types compliant (ZERO .innerHTML — pure DOM + createElementNS).
 * Mirrors titanium-settings.png in BOTH Light Mode (#F0F1F3 / #FFFFFF) and
 * Dark Mode (#000000 / #1C1C1E), plus full-screen COUI hamburger menu.
 * ========================================================================== */
;(function obreezeExtensionsCoui() {
  if (window.__obreezeCouiExtInstalled) return;
  window.__obreezeCouiExtInstalled = true;

  const SVG_NS = 'http://www.w3.org/2000/svg';
  const PATHS = {
    menu: 'M2.753 18h18.5a.75.75 0 0 1 .101 1.493l-.101.007h-18.5a.75.75 0 0 1-.102-1.494zh18.5zm0-6.497h18.5a.75.75 0 0 1 .101 1.493l-.101.007h-18.5a.75.75 0 0 1-.102-1.494zh18.5zm-.001-6.5h18.5a.75.75 0 0 1 .102 1.493l-.102.007h-18.5A.75.75 0 0 1 2.65 5.01zh18.5z',
    close: 'm4.397 4.554l.073-.084a.75.75 0 0 1 .976-.073l.084.073L12 10.939l6.47-6.47a.75.75 0 1 1 1.06 1.061L13.061 12l6.47 6.47a.75.75 0 0 1 .072.976l-.073.084a.75.75 0 0 1-.976.073l-.084-.073L12 13.061l-6.47 6.47a.75.75 0 0 1-1.06-1.061L10.939 12l-6.47-6.47a.75.75 0 0 1-.072-.976l.073-.084z',
    search: 'M16.102 17.162a8 8 0 1 1 1.06-1.06l4.618 4.618a.75.75 0 1 1-1.06 1.06zM17.5 11a6.5 6.5 0 1 0-13 0a6.5 6.5 0 0 0 13 0',
    extReg: 'M13 2.004a3 3 0 0 1 2.994 2.82l.005.175L18.25 5c.867 0 1.587.63 1.726 1.459l.018.148l.006.143v3.751h-1.998a1.5 1.5 0 0 0-1.48 1.24l-.016.132l-.005.128a1.5 1.5 0 0 0 1.24 1.48l.132.015l.128.005H20v3.752a1.75 1.75 0 0 1-1.607 1.744l-.143.006l-2.251-.001l-.004.173a3 3 0 0 1-2.638 2.802l-.18.016l-.177.005a3 3 0 0 1-2.995-2.82L10 19.002H7.75a1.75 1.75 0 0 1-1.726-1.458l-.018-.148L6 17.253L5.999 15l-.163-.005a3 3 0 0 1-2.803-2.638l-.016-.18L3.012 12a3 3 0 0 1 2.824-2.995L5.999 9L6 6.75c0-.867.63-1.587 1.458-1.726l.148-.018L7.75 5l2.249-.001l.006-.171a3 3 0 0 1 2.638-2.803l.18-.016zm0 1.5a1.5 1.5 0 0 0-1.493 1.356l-.007.145l-.002 1.494L7.75 6.5a.25.25 0 0 0-.243.193L7.5 6.75v3.751H6.011a1.5 1.5 0 0 0-.144 2.993l.144.007H7.5l.001 3.752a.25.25 0 0 0 .193.243l.057.007H11.5l.001 1.495a1.5 1.5 0 0 0 2.993.145L14.5 19l-.002-1.497h3.752a.25.25 0 0 0 .243-.192l.007-.057L18.499 15h-.523l-.18-.006a3.003 3.003 0 0 1-2.79-2.84l-.004-.178l.006-.18a3 3 0 0 1 2.819-2.79l.174-.005h.498L18.5 6.75a.25.25 0 0 0-.13-.22l-.063-.023l-.057-.007l-3.751-.001l.001-1.495a1.5 1.5 0 0 0-1.5-1.5',
    extFil: 'M13 2a2.47 2.47 0 0 1 2.47 2.47l-.001.53H19a1 1 0 0 1 1 1l-.001 3.499l-1.53.001a2.47 2.47 0 0 0-2.464 2.307L16 11.97v.06a2.47 2.47 0 0 0 2.307 2.465l.163.005l1.529-.001l.001 3.504a1 1 0 0 1-1 1l-3.531-.001v.528a2.47 2.47 0 1 1-4.939 0v-.528H7a1 1 0 0 1-1-1l-.001-3.531h-.53a2.47 2.47 0 0 1 0-4.94H6V6a1 1 0 0 1 1-1h3.53v-.53A2.47 2.47 0 0 1 13 2',
    permReg: 'M8.75 14.5a3.25 3.25 0 0 1 3.163 2.498L21.25 17a.75.75 0 0 1 .102 1.493l-.102.007l-9.337.001a3.251 3.251 0 0 1-6.326 0L2.75 18.5a.75.75 0 0 1-.102-1.493L2.75 17l2.837-.001A3.25 3.25 0 0 1 8.75 14.5m0 1.5a1.75 1.75 0 1 0 0 3.5a1.75 1.75 0 0 0 0-3.5m6.5-13a3.25 3.25 0 0 1 3.163 2.499l2.837.001a.75.75 0 0 1 .102 1.493L21.25 7l-2.837.001a3.252 3.252 0 0 1-6.326 0L2.75 7a.75.75 0 0 1-.102-1.493L2.75 5.5l9.337-.002A3.25 3.25 0 0 1 15.25 3m0 1.5a1.75 1.75 0 1 0 0 3.5a1.75 1.75 0 0 0 0-3.5',
    permFil: 'M8.75 14.5a3.25 3.25 0 0 1 3.163 2.5h9.337a.75.75 0 0 1 .102 1.493l-.102.007l-9.337.001a3.251 3.251 0 0 1-6.326 0L2.75 18.5a.75.75 0 0 1-.102-1.493L2.75 17h2.837a3.25 3.25 0 0 1 3.163-2.5M15.25 3a3.25 3.25 0 0 1 3.163 2.5h2.837a.75.75 0 0 1 .102 1.493L21.25 7l-2.837.001a3.252 3.252 0 0 1-6.326 0L2.75 7a.75.75 0 0 1-.102-1.493L2.75 5.5h9.337A3.25 3.25 0 0 1 15.25 3',
    keyReg: 'M19.745 5a2.25 2.25 0 0 1 2.25 2.25v9.505a2.25 2.25 0 0 1-2.25 2.25H4.25A2.25 2.25 0 0 1 2 16.755V7.25A2.25 2.25 0 0 1 4.25 5zm0 1.5H4.25a.75.75 0 0 0-.75.75v9.505c0 .414.336.75.75.75h15.495a.75.75 0 0 0 .75-.75V7.25a.75.75 0 0 0-.75-.75m-12.995 8h10.5a.75.75 0 0 1 .102 1.493L17.25 16H6.75a.75.75 0 0 1-.102-1.493zh10.5zM16.5 11a1 1 0 1 1 0 2a1 1 0 0 1 0-2m-5.995 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2m-3 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2m6 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2M6 8a1 1 0 1 1 0 2a1 1 0 0 1 0-2m2.995 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2m3 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2m3 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2m3 0a1 1 0 1 1 0 2a1 1 0 0 1 0-2',
    keyFil: 'M19.745 5a2.25 2.25 0 0 1 2.25 2.25v9.505a2.25 2.25 0 0 1-2.25 2.25H4.25A2.25 2.25 0 0 1 2 16.755V7.25A2.25 2.25 0 0 1 4.25 5zm-2.495 9.5H6.75l-.102.007a.75.75 0 0 0 0 1.486L6.75 16h10.5l.102-.007a.75.75 0 0 0 0-1.486zM16.5 11a1 1 0 1 0 0 2a1 1 0 0 0 0-2m-2.995 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2m-3 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2m-3 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2M6 8a1 1 0 1 0 0 2a1 1 0 0 0 0-2m2.995 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2m3 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2m3 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2m3 0a1 1 0 1 0 0 2a1 1 0 0 0 0-2',
    store: 'M7 7V5a3 3 0 0 1 5-2.236A3 3 0 0 1 17 5v2h1.5A1.5 1.5 0 0 1 20 8.5v10.005A3.495 3.495 0 0 1 16.505 22H8a4 4 0 0 1-4-4V8.5A1.5 1.5 0 0 1 5.5 7zm6.635 13.5a3.5 3.5 0 0 1-.625-1.995V8.5H5.5V18A2.5 2.5 0 0 0 8 20.5zM11.5 7V5a1.5 1.5 0 0 0-3 0v2zM13 7h2.5V5a1.5 1.5 0 0 0-2.656-.956c.101.3.156.622.156.956zm1.51 11.505a1.995 1.995 0 0 0 3.99 0V8.5h-3.99z',
  };

  function makeSvg(pathD, sizePx) {
    const svg = document.createElementNS(SVG_NS, 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('width', String(sizePx));
    svg.setAttribute('height', String(sizePx));
    svg.setAttribute('fill', 'currentColor');
    svg.setAttribute('aria-hidden', 'true');
    const p = document.createElementNS(SVG_NS, 'path');
    p.setAttribute('fill', 'currentColor');
    p.setAttribute('d', pathD);
    svg.appendChild(p);
    return svg;
  }

  function setSvgChild(container, pathD, sizePx) {
    while (container.firstChild) container.removeChild(container.firstChild);
    container.appendChild(makeSvg(pathD, sizePx));
  }

  function detectAccent() {
    const dark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    const fallback = dark ? '#3385FF' : '#0066FF';
    try {
      const probe = document.createElement('span');
      probe.style.color = 'AccentColor';
      probe.style.display = 'none';
      document.documentElement.appendChild(probe);
      const rgb = getComputedStyle(probe).color || '';
      probe.remove();
      const m = rgb.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
      if (m) {
        const r = +m[1], g = +m[2], b = +m[3];
        const sat = Math.max(r, g, b) - Math.min(r, g, b);
        const hex = '#' + [r, g, b].map(v => v.toString(16).padStart(2, '0')).join('').toLowerCase();
        if (sat >= 20 && hex !== '#0075ff' && hex !== '#0b57d0' && hex !== '#1a73e8' && hex !== '#a8c7fa'
            && hex !== '#8ab4f8') {
          return hex;
        }
      }
    } catch (_) {}
    return fallback;
  }

  function injectStyle(root, id, cssText) {
    if (!root) return;
    let st = root.querySelector('style#' + id);
    if (!st) {
      st = document.createElement('style');
      st.id = id;
      root.appendChild(st);
    }
    if (st.textContent !== cssText) st.textContent = cssText;
  }

  const BASE_VARS = () => {
    const accent = detectAccent();
    return `
      :host, :root {
        --ob-canvas: #F0F1F3;
        --ob-card: #FFFFFF;
        --ob-card-alt: #F4F5F7;
        --ob-btn-bg: #EDEEF1;
        --ob-text: #141414;
        --ob-text-sub: #6E6E73;
        --ob-hairline: rgba(0, 0, 0, 0.08);
        --ob-divider: rgba(0, 0, 0, 0.07);
        --ob-toggle-off: #D8DADC;
        --ob-accent: ${accent};
        --cr-toolbar-height: 0px;
        --md-background-color: #F0F1F3;
        --color-webui-page-background: #F0F1F3;
        --cr-card-background-color: #FFFFFF;
        --cr-card-border-radius: 22px;
        --cr-primary-text-color: #141414;
        --cr-secondary-text-color: #6E6E73;
        --cr-link-color: ${accent};
        --cr-toggle-checked-bar-color: ${accent};
        --cr-toggle-checked-button-color: #FFFFFF;
        --cr-toggle-unchecked-bar-color: #D8DADC;
        --cr-toggle-unchecked-button-color: #FFFFFF;
      }
      @media (prefers-color-scheme: dark) {
        :host, :root {
          --ob-canvas: #000000;
          --ob-card: #1C1C1E;
          --ob-card-alt: #242426;
          --ob-btn-bg: #2C2C30;
          --ob-text: #F5F5F7;
          --ob-text-sub: #8E8E93;
          --ob-hairline: rgba(255, 255, 255, 0.12);
          --ob-divider: rgba(255, 255, 255, 0.09);
          --ob-toggle-off: #3A3A3D;
          --ob-accent: ${accent};
          --md-background-color: #000000;
          --color-webui-page-background: #000000;
          --cr-card-background-color: #1C1C1E;
          --cr-primary-text-color: #F5F5F7;
          --cr-secondary-text-color: #8E8E93;
          --cr-toggle-checked-bar-color: ${accent};
          --cr-toggle-checked-button-color: #FFFFFF;
          --cr-toggle-unchecked-bar-color: #3A3A3D;
          --cr-toggle-unchecked-button-color: #FFFFFF;
        }
      }
    `;
  };

  function makeCouiSwitch(checked, disabled, onToggle) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'ob-switch' + (checked ? ' is-on' : '');
    btn.disabled = !!disabled;
    btn.setAttribute('role', 'switch');
    btn.setAttribute('aria-checked', checked ? 'true' : 'false');
    const thumb = document.createElement('span');
    thumb.className = 'ob-switch-thumb';
    btn.appendChild(thumb);
    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      onToggle();
    });
    return btn;
  }

  function enhanceCrButton(btnEl) {
    if (!btnEl) return;
    if (btnEl.shadowRoot) {
      injectStyle(btnEl.shadowRoot, 'ob-coui-btn-css', BASE_VARS() + `
        :host {
          background: var(--ob-btn-bg) !important;
          color: var(--ob-text) !important;
          border: none !important;
          box-shadow: none !important;
          border-radius: 999px !important;
          height: 36px !important;
          padding: 0 16px !important;
          font-size: 13.5px !important;
          font-weight: 500 !important;
          --text-color: var(--ob-text) !important;
          --hover-bg-color: var(--ob-btn-bg) !important;
          --border-color: transparent !important;
        }
        #hoverBackground, cr-ripple { display: none !important; }
      `);
    }
  }

  function enhanceCrToggle(toggleEl) {
    if (!toggleEl || !toggleEl.shadowRoot) return;
    injectStyle(toggleEl.shadowRoot, 'ob-coui-toggle-css', BASE_VARS() + `
      :host {
        width: 52px !important;
        height: 30px !important;
        min-width: 52px !important;
        --cr-toggle-width: 52px;
        --cr-toggle-bar-width: 52px;
        --cr-toggle-bar-height: 30px;
        --cr-toggle-knob-diameter: 24px;
      }
      #bar {
        width: 52px !important;
        height: 30px !important;
        border-radius: 999px !important;
        border: none !important;
        background: var(--ob-toggle-off) !important;
        opacity: 1 !important;
        box-sizing: border-box !important;
        top: 0 !important;
        left: 0 !important;
        transition: background-color 180ms cubic-bezier(.22,1,.36,1) !important;
      }
      :host([checked]) #bar {
        background: var(--ob-accent) !important;
      }
      #knob {
        width: 24px !important;
        height: 24px !important;
        border-radius: 50% !important;
        background: #FFFFFF !important;
        box-shadow: 0 2px 5px rgba(0, 0, 0, 0.22) !important;
        top: 3px !important;
        left: 3px !important;
        transform: translateX(0) !important;
        transition: transform 200ms cubic-bezier(.22,1,.36,1) !important;
      }
      :host([checked]) #knob {
        transform: translateX(22px) !important;
      }
      #ink, cr-ripple { display: none !important; }
    `);
  }

  function buildHeaderDom() {
    const wrap = document.createElement('div');
    wrap.className = 'ob-header-wrap';

    const titleRow = document.createElement('div');
    titleRow.className = 'ob-title-row';
    const menuBtn = document.createElement('button');
    menuBtn.type = 'button';
    menuBtn.className = 'ob-menu-btn';
    menuBtn.setAttribute('aria-label', 'Menu');
    menuBtn.appendChild(makeSvg(PATHS.menu, 21));
    const h1 = document.createElement('h1');
    h1.className = 'ob-title';
    h1.textContent = 'Extensions';
    titleRow.appendChild(menuBtn);
    titleRow.appendChild(h1);

    const searchPill = document.createElement('div');
    searchPill.className = 'ob-search-pill';
    const searchIc = document.createElement('span');
    searchIc.className = 'ob-search-ic';
    searchIc.appendChild(makeSvg(PATHS.search, 18));
    const inp = document.createElement('input');
    inp.className = 'ob-search-input';
    inp.type = 'search';
    inp.placeholder = 'Search extensions';
    inp.autocomplete = 'off';
    searchPill.appendChild(searchIc);
    searchPill.appendChild(inp);

    const settingsCard = document.createElement('div');
    settingsCard.className = 'ob-settings-card';

    const devRow = document.createElement('div');
    devRow.className = 'ob-settings-row';
    devRow.dataset.row = 'dev';
    const devLbl = document.createElement('span');
    devLbl.className = 'ob-row-label';
    devLbl.textContent = 'Developer mode';
    devRow.appendChild(devLbl);

    const pinRow = document.createElement('div');
    pinRow.className = 'ob-settings-row';
    pinRow.dataset.row = 'pin';
    pinRow.style.display = 'none';
    const pinLbl = document.createElement('span');
    pinLbl.className = 'ob-row-label';
    pinLbl.textContent = 'Pin new extensions to Toolbar';
    pinRow.appendChild(pinLbl);

    settingsCard.appendChild(devRow);
    settingsCard.appendChild(pinRow);

    wrap.appendChild(titleRow);
    wrap.appendChild(searchPill);
    wrap.appendChild(settingsCard);
    return { wrap, menuBtn, inp };
  }

  function enhanceToolbar(mgr, tb) {
    if (!tb || !tb.shadowRoot) return;
    const sr = tb.shadowRoot;
    injectStyle(sr, 'ob-coui-tb-css', BASE_VARS() + `
      :host {
        display: block !important;
        background: var(--ob-canvas) !important;
        padding: 14px 16px 8px 16px !important;
        box-sizing: border-box !important;
      }
      cr-toolbar { display: none !important; }
      #devDrawer {
        background: var(--ob-card) !important;
        border: 1px solid var(--ob-hairline) !important;
        border-radius: 20px !important;
        margin-top: 12px !important;
        padding: 10px 12px !important;
        box-shadow: 0 2px 8px rgba(0,0,0,0.03) !important;
        overflow: visible !important;
        height: auto !important;
        position: static !important;
      }
      #devDrawer[expanded] { display: block !important; }
      #devDrawer:not([expanded]) { display: none !important; }
      #buttonStrip {
        display: flex !important;
        flex-wrap: wrap !important;
        gap: 8px !important;
        padding: 0 !important;
        margin: 0 !important;
        position: static !important;
        top: auto !important;
      }
      .ob-header-wrap {
        display: flex;
        flex-direction: column;
        gap: 14px;
      }
      .ob-title-row {
        display: flex;
        align-items: center;
        gap: 12px;
        padding-top: 2px;
      }
      .ob-menu-btn {
        width: 42px;
        height: 42px;
        border-radius: 50%;
        border: 1px solid var(--ob-hairline);
        background: var(--ob-card);
        color: var(--ob-text);
        display: inline-flex;
        align-items: center;
        justify-content: center;
        padding: 0;
        cursor: pointer;
        box-shadow: 0 2px 8px rgba(0,0,0,0.04);
        flex-shrink: 0;
      }
      .ob-title {
        margin: 0;
        font-size: 28px;
        line-height: 34px;
        font-weight: 700;
        letter-spacing: -0.3px;
        color: var(--ob-text);
        font-family: system-ui, -apple-system, 'Roboto', sans-serif;
      }
      .ob-search-pill {
        display: flex;
        align-items: center;
        gap: 10px;
        height: 46px;
        border-radius: 999px;
        background: var(--ob-card);
        border: 1px solid var(--ob-hairline);
        padding: 0 16px;
        box-sizing: border-box;
      }
      .ob-search-ic {
        color: var(--ob-text-sub);
        display: inline-flex;
        flex-shrink: 0;
      }
      .ob-search-input {
        flex: 1;
        min-width: 0;
        border: none;
        outline: none;
        background: transparent;
        color: var(--ob-text);
        font-size: 15.5px;
        font-family: inherit;
      }
      .ob-search-input::placeholder { color: var(--ob-text-sub); }
      .ob-settings-card {
        background: var(--ob-card);
        border-radius: 22px;
        border: 1px solid var(--ob-hairline);
        overflow: hidden;
        box-shadow: 0 2px 10px rgba(0,0,0,0.03);
      }
      .ob-settings-row {
        display: flex;
        align-items: center;
        justify-content: space-between;
        padding: 15px 18px;
        min-height: 58px;
        box-sizing: border-box;
        gap: 12px;
      }
      .ob-settings-row + .ob-settings-row {
        position: relative;
      }
      .ob-settings-row + .ob-settings-row::before {
        content: '';
        position: absolute;
        top: 0; left: 18px; right: 18px;
        height: 1px;
        background: var(--ob-divider);
      }
      .ob-row-label {
        font-size: 16px;
        font-weight: 500;
        color: var(--ob-text);
      }
      .ob-switch {
        position: relative;
        width: 52px;
        height: 30px;
        border-radius: 999px;
        border: none;
        padding: 0;
        background: var(--ob-toggle-off);
        cursor: pointer;
        flex-shrink: 0;
        transition: background-color 180ms cubic-bezier(.22,1,.36,1);
      }
      .ob-switch.is-on { background: var(--ob-accent); }
      .ob-switch-thumb {
        position: absolute;
        top: 3px; left: 3px;
        width: 24px; height: 24px;
        border-radius: 50%;
        background: #FFFFFF;
        box-shadow: 0 2px 5px rgba(0,0,0,0.22);
        transition: transform 200ms cubic-bezier(.22,1,.36,1);
      }
      .ob-switch.is-on .ob-switch-thumb { transform: translateX(22px); }
    `);

    const realDevToggle = sr.querySelector('#devMode');
    if (realDevToggle) enhanceCrToggle(realDevToggle);
    sr.querySelectorAll('#buttonStrip cr-button').forEach(enhanceCrButton);

    const itemList = mgr.shadowRoot && mgr.shadowRoot.querySelector('extensions-item-list');
    const pinToggle = itemList && itemList.shadowRoot && itemList.shadowRoot.querySelector('#pinned-toggle');
    const pinContainer = itemList && itemList.shadowRoot && itemList.shadowRoot.querySelector('#pinned-toggle-container');
    const pinVisible = !!(pinToggle && pinContainer && !pinContainer.hidden);

    let wrap = sr.querySelector('.ob-header-wrap');
    if (!wrap) {
      const built = buildHeaderDom();
      wrap = built.wrap;
      sr.insertBefore(wrap, sr.firstChild);

      built.menuBtn.addEventListener('click', () => {
        tb.dispatchEvent(new CustomEvent('cr-toolbar-menu-click', { bubbles: true, composed: true }));
      });

      built.inp.addEventListener('input', () => {
        const q = built.inp.value || '';
        const crTb = sr.querySelector('cr-toolbar');
        const sf = crTb && crTb.shadowRoot && crTb.shadowRoot.querySelector('cr-toolbar-search-field');
        if (sf && typeof sf.setValue === 'function') {
          sf.setValue(q);
        }
        tb.dispatchEvent(new CustomEvent('search-changed', { detail: q, bubbles: true, composed: true }));
      });
    }

    const devRow = wrap.querySelector('[data-row="dev"]');
    if (devRow && realDevToggle) {
      let sw = devRow.querySelector('.ob-switch');
      if (!sw) {
        sw = makeCouiSwitch(!!realDevToggle.checked, !!realDevToggle.disabled, () => {
          realDevToggle.click();
          setTimeout(scheduleSweep, 60);
        });
        devRow.appendChild(sw);
      }
      const isOn = !!realDevToggle.checked || realDevToggle.hasAttribute('checked');
      sw.classList.toggle('is-on', isOn);
      sw.setAttribute('aria-checked', isOn ? 'true' : 'false');
    }

    const pinRow = wrap.querySelector('[data-row="pin"]');
    if (pinRow) {
      pinRow.style.display = pinVisible ? 'flex' : 'none';
      if (pinVisible && pinToggle) {
        let sw = pinRow.querySelector('.ob-switch');
        if (!sw) {
          sw = makeCouiSwitch(!!pinToggle.checked, !!pinToggle.disabled, () => {
            pinToggle.click();
            setTimeout(scheduleSweep, 60);
          });
          pinRow.appendChild(sw);
        }
        const isOn = !!pinToggle.checked || pinToggle.hasAttribute('checked');
        sw.classList.toggle('is-on', isOn);
        sw.setAttribute('aria-checked', isOn ? 'true' : 'false');
      }
    }
  }

  function enhanceDrawerAndSidebar(mgr) {
    if (!mgr || !mgr.shadowRoot) return;
    const drawer = mgr.shadowRoot.querySelector('cr-drawer');
    if (drawer && drawer.shadowRoot) {
      injectStyle(drawer.shadowRoot, 'ob-coui-drawer-css', BASE_VARS() + `
        :host {
          --cr-drawer-width: 100vw !important;
          --cr-drawer-background-color: var(--ob-canvas) !important;
        }
        #dialog {
          position: fixed !important;
          top: 0 !important;
          bottom: 0 !important;
          width: 100vw !important;
          max-width: 100vw !important;
          height: 100vh !important;
          max-height: 100vh !important;
          margin: 0 !important;
          padding: 0 !important;
          background: var(--ob-canvas) !important;
          border: none !important;
          border-radius: 0 !important;
          box-shadow: none !important;
        }
        :host([show_]) #dialog {
          left: 0 !important;
          right: 0 !important;
        }
        #dialog::backdrop {
          background: var(--ob-canvas) !important;
          opacity: 1 !important;
        }
        #container {
          width: 100% !important;
          max-width: 100% !important;
          height: 100% !important;
          background: var(--ob-canvas) !important;
          padding: 14px 16px 124px 16px !important;
          box-sizing: border-box !important;
          box-shadow: none !important;
          overflow-y: auto !important;
          overflow-x: hidden !important;
          scrollbar-width: none !important;
        }
        #container::-webkit-scrollbar { display: none !important; }
        .drawer-header {
          display: flex !important;
          align-items: center !important;
          gap: 12px !important;
          padding: 4px 0 18px 0 !important;
          border-bottom: none !important;
          min-height: 46px !important;
        }
        slot[name="header-icon"] { display: none !important; }
        #heading {
          font-size: 28px !important;
          font-weight: 700 !important;
          letter-spacing: -0.3px !important;
          color: var(--ob-text) !important;
          padding: 0 !important;
          margin: 0 !important;
        }
        .ob-drawer-close {
          width: 42px;
          height: 42px;
          border-radius: 50%;
          border: 1px solid var(--ob-hairline);
          background: var(--ob-card);
          color: var(--ob-text);
          display: inline-flex;
          align-items: center;
          justify-content: center;
          padding: 0;
          cursor: pointer;
          box-shadow: 0 2px 8px rgba(0,0,0,0.04);
          flex-shrink: 0;
        }
      `);
      const hdr = drawer.shadowRoot.querySelector('.drawer-header');
      if (hdr && !hdr.querySelector('.ob-drawer-close')) {
        const cbtn = document.createElement('button');
        cbtn.type = 'button';
        cbtn.className = 'ob-drawer-close';
        cbtn.setAttribute('aria-label', 'Close');
        cbtn.appendChild(makeSvg(PATHS.close, 20));
        cbtn.addEventListener('click', () => {
          if (typeof drawer.close === 'function') drawer.close();
          else if (typeof drawer.cancel === 'function') drawer.cancel();
        });
        hdr.insertBefore(cbtn, hdr.firstChild);
      }
    }

    const sidebars = mgr.shadowRoot.querySelectorAll('extensions-sidebar');
    sidebars.forEach((sb) => {
      if (!sb || !sb.shadowRoot) return;
      const ssr = sb.shadowRoot;
      injectStyle(ssr, 'ob-coui-sidebar-css', BASE_VARS() + `
        :host {
          display: block !important;
          width: 100% !important;
          background: transparent !important;
          padding: 0 !important;
        }
        cr-menu-selector, #sectionMenu {
          display: flex !important;
          flex-direction: column !important;
          background: var(--ob-card) !important;
          border-radius: 22px !important;
          border: 1px solid var(--ob-hairline) !important;
          padding: 6px 0 !important;
          overflow: hidden !important;
          box-shadow: 0 2px 10px rgba(0,0,0,0.03) !important;
        }
        a.cr-nav-menu-item {
          display: flex !important;
          align-items: center !important;
          gap: 14px !important;
          min-height: 56px !important;
          padding: 0 18px !important;
          margin: 0 !important;
          border-radius: 0 !important;
          background: transparent !important;
          background-color: transparent !important;
          color: var(--ob-text-sub) !important;
          font-size: 16px !important;
          font-weight: 400 !important;
          text-decoration: none !important;
          position: relative !important;
          box-sizing: border-box !important;
        }
        a.cr-nav-menu-item + a.cr-nav-menu-item::before {
          content: '';
          position: absolute;
          top: 0; left: 18px; right: 18px;
          height: 1px;
          background: var(--ob-divider);
        }
        /* ZERO blue Material active pill highlights! Active = Filled Fluent icon + pure black/white text */
        a.cr-nav-menu-item.selected,
        a.cr-nav-menu-item[aria-current="page"] {
          background: transparent !important;
          background-color: transparent !important;
          color: var(--ob-text) !important;
          font-weight: 600 !important;
        }
        a.cr-nav-menu-item cr-icon,
        a.cr-nav-menu-item cr-ripple,
        .separator,
        #web-store-icon {
          display: none !important;
        }
        .ob-nav-ic {
          width: 24px;
          height: 24px;
          display: inline-flex;
          align-items: center;
          justify-content: center;
          flex-shrink: 0;
          color: inherit;
        }
        #moreExtensions {
          margin-top: 14px !important;
          background: var(--ob-card) !important;
          border-radius: 22px !important;
          border: 1px solid var(--ob-hairline) !important;
          padding: 16px 18px !important;
          display: flex !important;
          align-items: center !important;
          gap: 14px !important;
          box-shadow: 0 2px 10px rgba(0,0,0,0.03) !important;
        }
        #discover-more-text {
          font-size: 15px !important;
          line-height: 21px !important;
          color: var(--ob-text-sub) !important;
        }
        #discover-more-text a {
          color: var(--ob-text) !important;
          font-weight: 600 !important;
          text-decoration: none !important;
        }
      `);

      const map = [
        ['#sectionsExtensions', PATHS.extFil, PATHS.extReg],
        ['#sectionsSitePermissions', PATHS.permFil, PATHS.permReg],
        ['#sectionsShortcuts', PATHS.keyFil, PATHS.keyReg],
      ];
      map.forEach(([sel, fil, reg]) => {
        const a = ssr.querySelector(sel);
        if (!a) return;
        let ic = a.querySelector('.ob-nav-ic');
        if (!ic) {
          ic = document.createElement('span');
          ic.className = 'ob-nav-ic';
          a.insertBefore(ic, a.firstChild);
        }
        const active = a.classList.contains('selected') || a.getAttribute('aria-current') === 'page';
        const state = active ? '1' : '0';
        if (ic.dataset.state !== state) {
          ic.dataset.state = state;
          setSvgChild(ic, active ? fil : reg, 22);
        }
      });

      const more = ssr.querySelector('#moreExtensions');
      if (more && !more.querySelector('.ob-nav-ic')) {
        const ic = document.createElement('span');
        ic.className = 'ob-nav-ic';
        ic.style.color = 'var(--ob-text)';
        setSvgChild(ic, PATHS.store, 22);
        more.insertBefore(ic, more.firstChild);
      }
    });
  }

  function enhanceItemList(itemList) {
    if (!itemList || !itemList.shadowRoot) return;
    const sr = itemList.shadowRoot;
    injectStyle(sr, 'ob-coui-list-css', BASE_VARS() + `
      :host {
        display: block !important;
        background: var(--ob-canvas) !important;
        padding: 4px 16px 128px 16px !important;
        box-sizing: border-box !important;
        height: auto !important;
      }
      #container {
        background: var(--ob-canvas) !important;
        padding: 0 !important;
        overflow: visible !important;
        height: auto !important;
      }
      #content-wrapper {
        max-width: 100% !important;
        padding: 0 !important;
        margin: 0 !important;
      }
      .section-header {
        display: block !important;
        margin: 14px 0 8px 0 !important;
        padding: 0 12px !important;
        font-size: 13.5px !important;
        font-weight: 500 !important;
        color: var(--ob-text-sub) !important;
        letter-spacing: 0.1px !important;
      }
      #pinned-toggle-container { display: none !important; }
      .items-container {
        display: flex !important;
        flex-direction: column !important;
        gap: 12px !important;
        padding: 0 !important;
        margin: 0 !important;
        grid-template-columns: 1fr !important;
      }
      extensions-item {
        width: 100% !important;
        max-width: 100% !important;
        margin: 0 !important;
      }
      #no-items {
        color: var(--ob-text-sub) !important;
        margin-top: 32px !important;
        text-align: center !important;
        font-size: 15px !important;
      }
    `);
    sr.querySelectorAll('extensions-item').forEach(enhanceItemCard);
  }

  function enhanceItemCard(item) {
    if (!item || !item.shadowRoot) return;
    const sr = item.shadowRoot;
    injectStyle(sr, 'ob-coui-item-css', BASE_VARS() + `
      :host {
        display: block !important;
        width: 100% !important;
        height: auto !important;
      }
      #card {
        background: var(--ob-card) !important;
        border-radius: 22px !important;
        border: 1px solid var(--ob-hairline) !important;
        box-shadow: 0 2px 10px rgba(0, 0, 0, 0.035) !important;
        padding: 16px 18px !important;
        height: auto !important;
        min-height: 0 !important;
        box-sizing: border-box !important;
      }
      #main {
        padding: 0 !important;
        gap: 14px !important;
        min-height: 0 !important;
      }
      #icon-wrapper {
        margin: 0 !important;
      }
      #icon {
        width: 44px !important;
        height: 44px !important;
        border-radius: 12px !important;
      }
      #name {
        font-size: 16.5px !important;
        font-weight: 600 !important;
        color: var(--ob-text) !important;
        margin-bottom: 4px !important;
      }
      #description, #version {
        font-size: 13.5px !important;
        line-height: 19px !important;
        color: var(--ob-text-sub) !important;
      }
      #button-strip {
        border-top: 1px solid var(--ob-divider) !important;
        margin-top: 14px !important;
        padding: 12px 0 0 0 !important;
        min-height: 0 !important;
        display: flex !important;
        align-items: center !important;
        justify-content: space-between !important;
        gap: 10px !important;
      }
      #button-strip .layout-horizontal-center {
        display: flex !important;
        align-items: center !important;
        gap: 10px !important;
        flex-wrap: wrap !important;
      }
      #enableToggle {
        margin-inline-start: auto !important;
      }
    `);
    sr.querySelectorAll('#button-strip cr-button').forEach(enhanceCrButton);
    const tog = sr.querySelector('#enableToggle');
    if (tog) enhanceCrToggle(tog);
  }

  let scheduled = false;
  function scheduleSweep() {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(() => {
      scheduled = false;
      try {
        sweep();
      } catch (e) {
        try { console.error('[OBreezeExt] sweep err:', e); } catch (_) {}
      }
    });
  }

  const observed = new WeakSet();
  function watch(node) {
    if (!node || observed.has(node)) return;
    observed.add(node);
    const mo = new MutationObserver(scheduleSweep);
    mo.observe(node, { childList: true, subtree: true, attributes: true, attributeFilter: ['checked', 'hidden', 'class', 'aria-current', 'open', 'expanded', 'show_'] });
  }

  function sweep() {
    injectStyle(document.head, 'ob-coui-doc-css', BASE_VARS() + `
      html, body {
        background: var(--ob-canvas) !important;
        color: var(--ob-text) !important;
        height: auto !important;
        min-height: 100% !important;
        overflow-y: auto !important;
        overflow-x: hidden !important;
        font-family: system-ui, -apple-system, 'Roboto', sans-serif !important;
      }
      html.loading.in-dev-mode body::before { display: none !important; }
    `);

    const mgr = document.querySelector('extensions-manager');
    if (!mgr || !mgr.shadowRoot) return;
    watch(mgr.shadowRoot);
    injectStyle(mgr.shadowRoot, 'ob-coui-mgr-css', BASE_VARS() + `
      :host {
        display: block !important;
        background: var(--ob-canvas) !important;
        min-height: 100vh !important;
        height: auto !important;
      }
      #container {
        display: block !important;
        background: var(--ob-canvas) !important;
        overflow: visible !important;
        height: auto !important;
      }
      #left, #right {
        display: none !important;
      }
      #viewManager, cr-view-manager {
        display: block !important;
        width: 100% !important;
        max-width: 100% !important;
        height: auto !important;
        min-height: 200px !important;
        background: var(--ob-canvas) !important;
        overflow: visible !important;
        position: relative !important;
      }
      extensions-detail-view, extensions-keyboard-shortcuts, extensions-site-permissions {
        padding: 8px 16px 128px 16px !important;
        box-sizing: border-box !important;
      }
    `);

    const vm = mgr.shadowRoot.querySelector('cr-view-manager');
    if (vm && vm.shadowRoot) {
      injectStyle(vm.shadowRoot, 'ob-coui-vm-css', `
        :host ::slotted(.active),
        :host ::slotted(.closing) {
          display: block !important;
          position: static !important;
          height: auto !important;
          inset: auto !important;
        }
      `);
    }

    try {
      const tb = mgr.shadowRoot.querySelector('extensions-toolbar');
      if (tb && tb.shadowRoot) {
        watch(tb.shadowRoot);
        enhanceToolbar(mgr, tb);
      }
    } catch (e) { console.error('[OBreezeExt] tb err:', e); }

    try {
      const itemList = mgr.shadowRoot.querySelector('extensions-item-list');
      if (itemList && itemList.shadowRoot) {
        watch(itemList.shadowRoot);
        enhanceItemList(itemList);
      }
    } catch (e) { console.error('[OBreezeExt] list err:', e); }

    try {
      const drawer = mgr.shadowRoot.querySelector('cr-drawer');
      if (drawer && drawer.shadowRoot) watch(drawer.shadowRoot);
      mgr.shadowRoot.querySelectorAll('extensions-sidebar').forEach(sb => {
        if (sb.shadowRoot) watch(sb.shadowRoot);
      });
      enhanceDrawerAndSidebar(mgr);
    } catch (e) { console.error('[OBreezeExt] drawer err:', e); }
  }

  watch(document.documentElement);
  if (window.matchMedia) {
    try {
      window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', scheduleSweep);
    } catch (_) {}
  }
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', scheduleSweep, { once: true });
  } else {
    scheduleSweep();
  }
  setTimeout(scheduleSweep, 120);
  setTimeout(scheduleSweep, 450);
})();
