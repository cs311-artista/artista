package com.artista.artista.ui.map

/** Hides points of interest (restaurants, shops, ...) so only our artwork pins stand out. */
const val MAP_STYLE_JSON =
    """
    [
      { "featureType": "poi", "stylers": [{ "visibility": "off" }] },
    ]
    """
