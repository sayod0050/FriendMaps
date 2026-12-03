package com.example.ui.components

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.LiveLocation
import com.example.data.model.Meetup
import com.example.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

data class MapCameraTarget(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double = 14.5,
    val requestId: Long = System.nanoTime()
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LeafletMapView(
    modifier: Modifier = Modifier,
    initialLatitude: Double,
    initialLongitude: Double,
    initialZoom: Double = 12.0,
    selfLocation: Pair<Double, Double>?,
    selfAccuracyMeters: Double? = null,
    myProfile: UserProfile?,
    myStatusNote: String,
    friendLocations: List<LiveLocation>,
    friendProfilesByUid: Map<String, UserProfile>,
    meetups: List<Meetup>,
    cameraTarget: MapCameraTarget?
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPageReady by remember { mutableStateOf(false) }

    val payloadJson = remember(
        selfLocation,
        selfAccuracyMeters,
        myProfile?.displayName,
        myProfile?.username,
        myProfile?.locationSharingEnabled,
        myStatusNote,
        friendLocations,
        friendProfilesByUid,
        meetups
    ) {
        buildMapPayloadJson(
            selfLocation = selfLocation,
            selfAccuracyMeters = selfAccuracyMeters,
            myProfile = myProfile,
            myStatusNote = myStatusNote,
            friendLocations = friendLocations,
            friendProfilesByUid = friendProfilesByUid,
            meetups = meetups
        )
    }

    LaunchedEffect(isPageReady, payloadJson) {
        val webView = webViewRef ?: return@LaunchedEffect
        if (isPageReady) {
            val quoted = JSONObject.quote(payloadJson)
            webView.evaluateJavascript("window.updateFriendMapData($quoted);", null)
        }
    }

    LaunchedEffect(isPageReady, cameraTarget?.requestId) {
        val webView = webViewRef ?: return@LaunchedEffect
        val target = cameraTarget ?: return@LaunchedEffect
        if (isPageReady) {
            webView.evaluateJavascript(
                "window.flyToPoint(${target.latitude}, ${target.longitude}, ${target.zoom});",
                null
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(0xFF060A14.toInt())
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        isPageReady = true
                    }
                }
                val html = buildLeafletHtml(initialLatitude, initialLongitude, initialZoom)
                loadDataWithBaseURL(
                    "https://friendmap.local/",
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
                webViewRef = this
            }
        }
    )
}

private fun buildMapPayloadJson(
    selfLocation: Pair<Double, Double>?,
    selfAccuracyMeters: Double?,
    myProfile: UserProfile?,
    myStatusNote: String,
    friendLocations: List<LiveLocation>,
    friendProfilesByUid: Map<String, UserProfile>,
    meetups: List<Meetup>
): String {
    val root = JSONObject()

    if (selfLocation != null) {
        val isSharing = myProfile?.locationSharingEnabled == true
        val accText = selfAccuracyMeters?.let { " (±${it.toInt()}m)" }.orEmpty()
        val selfNote = if (isSharing) {
            (myStatusNote.ifBlank { "Sharing live with friends" }) + accText
        } else {
            "Only visible to you$accText"
        }
        root.put(
            "self",
            JSONObject().apply {
                put("lat", selfLocation.first)
                put("lng", selfLocation.second)
                put("accuracy", selfAccuracyMeters ?: 0.0)
                put("name", myProfile?.displayName?.ifBlank { "You" } ?: "You")
                put("username", myProfile?.username?.ifBlank { "me" } ?: "me")
                put("note", selfNote)
            }
        )
    }

    val friendsArr = JSONArray()
    friendLocations.forEach { loc ->
        val profile = friendProfilesByUid[loc.userId]
        val initials = loc.displayName.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "FM" }

        friendsArr.put(
            JSONObject().apply {
                put("uid", loc.userId)
                put("lat", loc.latitude)
                put("lng", loc.longitude)
                put("name", loc.displayName)
                put("username", loc.username)
                put("code", loc.friendMapId)
                put("note", loc.statusNote)
                put("initials", initials)
                put("accent", profile?.avatarColorHex ?: "#8B5CF6")
                put("online", profile?.online ?: true)
            }
        )
    }
    root.put("friends", friendsArr)

    val meetupsArr = JSONArray()
    meetups.forEach { meetup ->
        meetupsArr.put(
            JSONObject().apply {
                put("id", meetup.id)
                put("lat", meetup.latitude)
                put("lng", meetup.longitude)
                put("title", meetup.title)
                put("place", meetup.placeName)
                put("time", meetup.scheduledTimeText)
                put("going", meetup.attendingUids.size)
            }
        )
    }
    root.put("meetups", meetupsArr)

    return root.toString()
}

private fun buildLeafletHtml(lat: Double, lng: Double, zoom: Double): String {
    return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    html, body, #map {
      height: 100%;
      width: 100%;
      margin: 0;
      padding: 0;
      background: #060a14;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    }
    .leaflet-tile-pane {
      filter: invert(100%) hue-rotate(202deg) brightness(90%) contrast(94%) saturate(88%);
    }
    .leaflet-control-attribution {
      background: rgba(11, 18, 33, 0.82) !important;
      color: #94a3b8 !important;
      font-size: 10px !important;
      border-top-left-radius: 8px;
    }
    .leaflet-control-attribution a {
      color: #60a5fa !important;
    }
    .leaflet-popup-content-wrapper, .leaflet-popup-tip {
      background: #111a2e !important;
      color: #f8fafc !important;
      border: 1px solid #233252;
      box-shadow: 0 10px 25px rgba(0, 0, 0, 0.55);
      border-radius: 14px !important;
    }
    .leaflet-popup-close-button {
      color: #94a3b8 !important;
    }
    .fm-self-pin {
      width: 22px;
      height: 22px;
      border-radius: 50%;
      background: #3b82f6;
      border: 3px solid #ffffff;
      box-shadow: 0 0 0 8px rgba(59, 130, 246, 0.28), 0 0 18px rgba(59, 130, 246, 0.85);
      animation: fmPulse 2s infinite;
    }
    @keyframes fmPulse {
      0% { box-shadow: 0 0 0 4px rgba(59, 130, 246, 0.38), 0 0 14px rgba(59, 130, 246, 0.8); }
      70% { box-shadow: 0 0 0 16px rgba(59, 130, 246, 0.0), 0 0 18px rgba(59, 130, 246, 0.9); }
      100% { box-shadow: 0 0 0 4px rgba(59, 130, 246, 0.38), 0 0 14px rgba(59, 130, 246, 0.8); }
    }
    .fm-friend-pin {
      position: relative;
      width: 40px;
      height: 40px;
      border-radius: 50%;
      background: linear-gradient(135deg, #1d3461, #2b1f54);
      border: 2.5px solid #8b5cf6;
      color: #f8fafc;
      font-weight: 700;
      font-size: 13px;
      display: flex;
      align-items: center;
      justify-content: center;
      box-shadow: 0 4px 14px rgba(139, 92, 246, 0.55);
    }
    .fm-online-dot {
      position: absolute;
      bottom: -2px;
      right: -2px;
      width: 12px;
      height: 12px;
      border-radius: 50%;
      border: 2px solid #060a14;
      background: #10b981;
    }
    .fm-meetup-pin {
      width: 34px;
      height: 34px;
      border-radius: 12px;
      background: linear-gradient(135deg, #06b6d4, #3b82f6);
      border: 2px solid #e0f2fe;
      color: #ffffff;
      font-weight: 700;
      font-size: 14px;
      display: flex;
      align-items: center;
      justify-content: center;
      box-shadow: 0 4px 14px rgba(6, 182, 212, 0.6);
    }
    .fm-popup-title { font-weight: 700; font-size: 14px; color: #f8fafc; margin-bottom: 2px; }
    .fm-popup-sub { font-size: 12px; color: #94a3b8; margin-bottom: 4px; }
    .fm-popup-note { font-size: 12px; color: #67e8f9; margin-top: 4px; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    const map = L.map('map', {
      center: [$lat, $lng],
      zoom: $zoom,
      zoomControl: false
    });

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap'
    }).addTo(map);

    const markerLayer = L.layerGroup().addTo(map);

    function createPopupEl(title, sub, note) {
      const wrap = document.createElement('div');
      const t = document.createElement('div');
      t.className = 'fm-popup-title';
      t.textContent = title || '';
      wrap.appendChild(t);

      if (sub) {
        const s = document.createElement('div');
        s.className = 'fm-popup-sub';
        s.textContent = sub;
        wrap.appendChild(s);
      }
      if (note) {
        const n = document.createElement('div');
        n.className = 'fm-popup-note';
        n.textContent = note;
        wrap.appendChild(n);
      }
      return wrap;
    }

    function safeHex(hex) {
      return /^#[0-9A-Fa-f]{6}$/.test(hex || '') ? hex : '#8b5cf6';
    }

    window.flyToPoint = function(lat, lng, zoom) {
      if (typeof lat === 'number' && typeof lng === 'number') {
        map.flyTo([lat, lng], zoom || 14.5, { duration: 0.7 });
      }
    };

    window.updateFriendMapData = function(rawJson) {
      let data;
      try {
        data = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
      } catch (e) {
        return;
      }
      markerLayer.clearLayers();

      if (data.self) {
        if (typeof data.self.accuracy === 'number' && data.self.accuracy > 5) {
          L.circle([data.self.lat, data.self.lng], {
            radius: Math.min(data.self.accuracy, 2500),
            color: '#3b82f6',
            weight: 1,
            opacity: 0.45,
            fillColor: '#3b82f6',
            fillOpacity: 0.12
          }).addTo(markerLayer);
        }
        const selfIcon = L.divIcon({
          className: '',
          html: '<div class="fm-self-pin"></div>',
          iconSize: [22, 22],
          iconAnchor: [11, 11]
        });
        L.marker([data.self.lat, data.self.lng], { icon: selfIcon })
          .bindPopup(createPopupEl(data.self.name + ' (You)', '@' + data.self.username, data.self.note))
          .addTo(markerLayer);
      }

      if (Array.isArray(data.friends)) {
        data.friends.forEach(function(f) {
          const el = document.createElement('div');
          el.className = 'fm-friend-pin';
          el.style.borderColor = safeHex(f.accent);
          el.textContent = (f.initials || 'FM').slice(0, 2);
          if (f.online) {
            const dot = document.createElement('span');
            dot.className = 'fm-online-dot';
            el.appendChild(dot);
          }
          const icon = L.divIcon({
            className: '',
            html: el.outerHTML,
            iconSize: [40, 40],
            iconAnchor: [20, 20]
          });
          L.marker([f.lat, f.lng], { icon: icon })
            .bindPopup(createPopupEl(f.name, '@' + f.username + ' • ' + f.code, f.note))
            .addTo(markerLayer);
        });
      }

      if (Array.isArray(data.meetups)) {
        data.meetups.forEach(function(m) {
          const icon = L.divIcon({
            className: '',
            html: '<div class="fm-meetup-pin">★</div>',
            iconSize: [34, 34],
            iconAnchor: [17, 17]
          });
          L.marker([m.lat, m.lng], { icon: icon })
            .bindPopup(createPopupEl(m.title, m.place + ' • ' + m.time, m.going + ' going'))
            .addTo(markerLayer);
        });
      }
    };
  </script>
</body>
</html>
    """.trimIndent()
}
