package com.roomscreens.app

/**
 * Dark-glass spatial HTML starter surfaces hosted inside 3D WebView panels.
 * Uses pure inline SVG vector icons (zero emoji glyphs), strict RTL Modern Standard Arabic,
 * and a calibrated responsive viewport so text stays crisp on high-DPI phones.
 */
object SpatialPagesHtml {

    private val COMMON_HEAD_CSS = """
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
        <style>
          * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
          html, body {
            margin: 0;
            padding: 0;
            width: 100%;
            height: 100%;
            background: #141720;
            color: #F4F7FC;
            font-family: -apple-system, "Segoe UI", Roboto, "Noto Sans Arabic", sans-serif;
            overflow: hidden;
          }
          body {
            background:
              radial-gradient(circle at 12% 10%, rgba(56, 139, 253, 0.20), transparent 46%),
              radial-gradient(circle at 88% 92%, rgba(0, 188, 212, 0.14), transparent 48%),
              linear-gradient(160deg, #161A26 0%, #11141D 100%);
            padding: 16px;
            display: flex;
            flex-direction: column;
            gap: 12px;
          }
          a { text-decoration: none; color: inherit; }
          .glass-bar {
            display: flex;
            align-items: center;
            justify-content: space-between;
            background: rgba(255, 255, 255, 0.06);
            border: 1px solid rgba(255, 255, 255, 0.13);
            border-radius: 999px;
            padding: 8px 14px;
          }
          .title-row {
            display: flex;
            align-items: center;
            gap: 8px;
            font-size: 15px;
            font-weight: 700;
            color: #FFFFFF;
          }
          .status-chip {
            font-size: 12px;
            font-weight: 600;
            padding: 3px 10px;
            border-radius: 999px;
            background: rgba(79, 195, 247, 0.16);
            border: 1px solid rgba(79, 195, 247, 0.34);
            color: #9EE2FF;
          }
          .search-form {
            display: flex;
            align-items: center;
            gap: 8px;
            background: rgba(255, 255, 255, 0.08);
            border: 1px solid rgba(255, 255, 255, 0.18);
            border-radius: 16px;
            padding: 6px 10px 6px 6px;
          }
          .search-form input {
            flex: 1;
            min-width: 0;
            border: none;
            outline: none;
            background: transparent;
            color: #FFFFFF;
            font-size: 15px;
            padding: 6px 4px;
          }
          .search-form input::placeholder {
            color: #96A3B8;
          }
          .search-btn {
            border: none;
            outline: none;
            background: linear-gradient(135deg, #29B6F6 0%, #1565C0 100%);
            color: #FFFFFF;
            border-radius: 12px;
            height: 36px;
            padding: 0 14px;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 6px;
            font-size: 14px;
            font-weight: 700;
            cursor: pointer;
          }
          .section-label {
            font-size: 13px;
            font-weight: 600;
            color: #9AA8BE;
            padding: 0 4px;
          }
          .tile-grid {
            display: grid;
            grid-template-columns: repeat(2, 1fr);
            gap: 10px;
            flex: 1;
          }
          .tile-card {
            display: flex;
            align-items: center;
            gap: 11px;
            background: rgba(255, 255, 255, 0.065);
            border: 1px solid rgba(255, 255, 255, 0.12);
            border-radius: 16px;
            padding: 10px 12px;
            min-height: 70px;
          }
          .tile-card:active {
            background: rgba(255, 255, 255, 0.14);
          }
          .icon-badge {
            width: 40px;
            height: 40px;
            border-radius: 12px;
            display: flex;
            align-items: center;
            justify-content: center;
            flex-shrink: 0;
            border: 1px solid rgba(255, 255, 255, 0.22);
          }
          .tile-text {
            display: flex;
            flex-direction: column;
            gap: 2px;
            min-width: 0;
          }
          .tile-title {
            font-size: 15px;
            font-weight: 700;
            color: #FFFFFF;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
          }
          .tile-sub {
            font-size: 12px;
            color: #9BA8BC;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
          }
          .footer-hint {
            text-align: center;
            font-size: 12px;
            color: #96A4B8;
            background: rgba(255, 255, 255, 0.045);
            border: 1px solid rgba(255, 255, 255, 0.09);
            border-radius: 12px;
            padding: 7px 10px;
          }
        </style>
    """.trimIndent()

    fun browserHomeHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>$COMMON_HEAD_CSS</head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none">
                <circle cx="12" cy="12" r="9" stroke="#64B5F6" stroke-width="2"/>
                <path d="M3.5 12h17M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18" stroke="#64B5F6" stroke-width="1.8"/>
              </svg>
              <span>متصفح الويب</span>
            </div>
            <span class="status-chip">متصفح مكاني</span>
          </div>

          <form class="search-form" action="https://duckduckgo.com/" method="get">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" style="flex-shrink:0;opacity:0.75;">
              <circle cx="11" cy="11" r="7" stroke="#CBD5E1" stroke-width="2"/>
              <path d="M16.5 16.5L21 21" stroke="#CBD5E1" stroke-width="2" stroke-linecap="round"/>
            </svg>
            <input type="search" name="q" placeholder="ابحث في الويب عبر DuckDuckGo..." autocomplete="off" />
            <button class="search-btn" type="submit">بحث</button>
          </form>

          <div class="section-label">اختصارات سريعة</div>

          <div class="tile-grid">
            <a class="tile-card" href="https://m.youtube.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#EF5350,#B71C1C);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="#FFFFFF">
                  <path d="M8 6.5v11l9.5-5.5L8 6.5z"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">يوتيوب</span>
                <span class="tile-sub">مشاهدة مباشرة</span>
              </div>
            </a>

            <a class="tile-card" href="https://ar.wikipedia.org">
              <div class="icon-badge" style="background:linear-gradient(135deg,#26A69A,#00695C);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H20v17H6.5A2.5 2.5 0 0 0 4 22V5.5z"/>
                  <path d="M8 7h8M8 11h6"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">ويكيبيديا</span>
                <span class="tile-sub">الموسوعة العربية</span>
              </div>
            </a>

            <a class="tile-card" href="https://duckduckgo.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#42A5F5,#1565C0);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2">
                  <circle cx="11" cy="11" r="6.5"/>
                  <path d="M16 16l4.5 4.5" stroke-linecap="round"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">بحث سريع</span>
                <span class="tile-sub">تصفح خاص</span>
              </div>
            </a>

            <a class="tile-card" href="https://news.google.com/?hl=ar">
              <div class="icon-badge" style="background:linear-gradient(135deg,#5C6BC0,#283593);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="4" width="18" height="16" rx="2"/>
                  <path d="M7 8h10M7 12h6M7 16h8"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">أخبار</span>
                <span class="tile-sub">آخر العناوين</span>
              </div>
            </a>

            <a class="tile-card" href="https://www.crazygames.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#6A1B9A);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="7" width="18" height="10" rx="5"/>
                  <path d="M8 10v4M6 12h4"/>
                  <circle cx="15.5" cy="11" r="1" fill="#FFFFFF"/>
                  <circle cx="17.5" cy="13" r="1" fill="#FFFFFF"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">ألعاب ويب</span>
                <span class="tile-sub">لعب فوري</span>
              </div>
            </a>

            <a class="tile-card" href="https://www.openstreetmap.org">
              <div class="icon-badge" style="background:linear-gradient(135deg,#66BB6A,#2E7D32);">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M12 21s6-5.2 6-10.5a6 6 0 1 0-12 0C6 15.8 12 21 12 21z"/>
                  <circle cx="12" cy="10.5" r="2"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">خرائط</span>
                <span class="tile-sub">استكشاف العالم</span>
              </div>
            </a>
          </div>

          <div class="footer-hint">اسحب الشريط السفلي للتحريك أو اقرص بإصبعين لتكبير النافذة</div>
        </body>
        </html>
    """.trimIndent()

    fun videoHubHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>
          $COMMON_HEAD_CSS
          <style>
            .hero-card {
              display: flex;
              flex-direction: column;
              justify-content: space-between;
              padding: 16px;
              border-radius: 18px;
              background: linear-gradient(135deg, rgba(229, 57, 53, 0.34), rgba(28, 32, 46, 0.92));
              border: 1px solid rgba(255, 138, 128, 0.32);
              flex: 1.25;
              gap: 10px;
            }
            .hero-top {
              display: flex;
              align-items: center;
              gap: 12px;
            }
            .play-circle {
              width: 48px;
              height: 48px;
              border-radius: 50%;
              background: linear-gradient(135deg, #FF5252, #C62828);
              display: flex;
              align-items: center;
              justify-content: center;
              flex-shrink: 0;
              box-shadow: 0 6px 18px rgba(198, 40, 40, 0.45);
            }
            .hero-cta {
              align-self: flex-start;
              background: rgba(255, 255, 255, 0.16);
              border: 1px solid rgba(255, 255, 255, 0.28);
              color: #FFFFFF;
              border-radius: 999px;
              padding: 6px 14px;
              font-size: 13px;
              font-weight: 700;
            }
            .action-pair {
              display: grid;
              grid-template-columns: 1fr 1fr;
              gap: 10px;
            }
            .action-card {
              display: flex;
              flex-direction: column;
              gap: 6px;
              padding: 12px;
              border-radius: 16px;
              background: rgba(255, 255, 255, 0.065);
              border: 1px solid rgba(255, 255, 255, 0.12);
            }
            .media-strip {
              display: flex;
              align-items: center;
              justify-content: space-around;
              background: rgba(255, 255, 255, 0.07);
              border: 1px solid rgba(255, 255, 255, 0.15);
              border-radius: 999px;
              padding: 8px 12px;
            }
            .ctrl-btn {
              width: 40px;
              height: 40px;
              border-radius: 50%;
              display: flex;
              align-items: center;
              justify-content: center;
              background: rgba(255, 255, 255, 0.08);
            }
            .ctrl-btn.primary {
              width: 44px;
              height: 44px;
              background: #FFFFFF;
            }
          </style>
        </head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="#FF6E6E">
                <rect x="2" y="5" width="20" height="14" rx="4"/>
                <path d="M10 9l6 3-6 3V9z" fill="#141720"/>
              </svg>
              <span>مقاطع الفيديو</span>
            </div>
            <span class="status-chip" style="background:rgba(255,82,82,0.18);border-color:rgba(255,138,128,0.38);color:#FFCDD2;">وسائط حية</span>
          </div>

          <a class="hero-card" href="https://m.youtube.com">
            <div class="hero-top">
              <div class="play-circle">
                <svg width="24" height="24" viewBox="0 0 24 24" fill="#FFFFFF">
                  <path d="M8.5 6.5v11l9.5-5.5-9.5-5.5z"/>
                </svg>
              </div>
              <div>
                <div style="font-size:17px;font-weight:700;color:#FFFFFF;margin-bottom:3px;">يوتيوب للمتصفح</div>
                <div style="font-size:13px;color:#DCE4F2;line-height:1.4;">شاهد المقاطع مباشرة داخل النافذة ثلاثية الأبعاد</div>
              </div>
            </div>
            <span class="hero-cta">فتح يوتيوب الآن</span>
          </a>

          <div class="action-pair">
            <a class="action-card" href="https://roomscreens.local/action/gallery">
              <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#5E35B1);width:36px;height:36px;">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="4" width="18" height="16" rx="2.5"/>
                  <path d="M3 16l5-5 4 4 3-3 6 5"/>
                  <circle cx="9" cy="9" r="1.5" fill="#FFFFFF"/>
                </svg>
              </div>
              <div class="tile-title">معرض الجهاز</div>
              <div class="tile-sub">تشغيل فيديو محلي</div>
            </a>

            <a class="action-card" href="https://roomscreens.local/action/cinema">
              <div class="icon-badge" style="background:linear-gradient(135deg,#26C6DA,#00838F);width:36px;height:36px;">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M3 7c5-2 13-2 18 0v10c-5-2-13-2-18 0V7z"/>
                </svg>
              </div>
              <div class="tile-title">سينما ٧٦°</div>
              <div class="tile-sub">توسيع منحنٍ فوري</div>
            </a>
          </div>

          <div class="media-strip">
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_prev" aria-label="ترجيع">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="#FFFFFF">
                <path d="M11 18V6l-8.5 6 8.5 6zm.5-6l8.5 6V6l-8.5 6z"/>
              </svg>
            </a>
            <a class="ctrl-btn primary" href="https://roomscreens.local/action/media_play" aria-label="تشغيل وإيقاف">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="#141720">
                <path d="M8 5v14l11-7z"/>
              </svg>
            </a>
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_next" aria-label="تقديم">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="#FFFFFF">
                <path d="M4 18l8.5-6L4 6v12zm9-12v12l8.5-6L13 6z"/>
              </svg>
            </a>
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_mute" aria-label="الصوت">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                <path d="M11 5L6 9H3v6h3l5 4V5z" fill="#FFFFFF"/>
                <path d="M15.5 8.5a5 5 0 0 1 0 7M18.5 6a8.5 8.5 0 0 1 0 12" stroke-linecap="round"/>
              </svg>
            </a>
          </div>
        </body>
        </html>
    """.trimIndent()

    fun curvedCinemaHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>
          $COMMON_HEAD_CSS
          <style>
            body { padding: 18px 22px; gap: 14px; }
            .cinema-hero {
              flex: 1;
              border-radius: 20px;
              background: linear-gradient(135deg, rgba(21, 101, 192, 0.28), rgba(0, 137, 123, 0.22));
              border: 1px solid rgba(255, 255, 255, 0.16);
              padding: 18px 22px;
              display: flex;
              flex-direction: column;
              justify-content: space-between;
            }
            .cinema-grid {
              display: grid;
              grid-template-columns: repeat(3, 1fr);
              gap: 12px;
            }
          </style>
        </head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#4FC3F7" stroke-width="2">
                <path d="M2.5 6.5c5.5-2.2 13.5-2.2 19 0v11c-5.5-2.2-13.5-2.2-19 0v-11z"/>
              </svg>
              <span>شاشة السينما المنحنية</span>
            </div>
            <span class="status-chip">انحناء تلقائي ٧٦°</span>
          </div>

          <div class="cinema-hero">
            <div>
              <div style="font-size:20px;font-weight:700;margin-bottom:6px;">عرض سينمائي واسع محيط بك</div>
              <div style="font-size:14px;color:#D6E0F0;line-height:1.5;">تلتف الشاشة بانسيابية عند تجاوز عرض ٦٠° لتجربة مشاهدة غامرة داخل غرفتك أو أي بيئة افتراضية.</div>
            </div>

            <div class="cinema-grid">
              <a class="tile-card" href="https://m.youtube.com">
                <div class="icon-badge" style="background:linear-gradient(135deg,#EF5350,#B71C1C);">
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="#FFFFFF"><path d="M8 6.5v11l9.5-5.5L8 6.5z"/></svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">يوتيوب</span>
                  <span class="tile-sub">مشاهدة عريضة</span>
                </div>
              </a>

              <a class="tile-card" href="https://roomscreens.local/action/gallery">
                <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#5E35B1);">
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                    <rect x="3" y="4" width="18" height="16" rx="2.5"/>
                    <path d="M3 16l5-5 4 4 3-3 6 5"/>
                  </svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">فيديو محلي</span>
                  <span class="tile-sub">من المعرض</span>
                </div>
              </a>

              <a class="tile-card" href="https://duckduckgo.com">
                <div class="icon-badge" style="background:linear-gradient(135deg,#42A5F5,#1565C0);">
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                    <circle cx="11" cy="11" r="6.5"/><path d="M16 16l4.5 4.5" stroke-linecap="round"/>
                  </svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">بحث الويب</span>
                  <span class="tile-sub">تصفح عريض</span>
                </div>
              </a>
            </div>
          </div>
        </body>
        </html>
    """.trimIndent()
}
