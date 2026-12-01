package com.example.map

import com.example.data.db.LabelDensity
import com.example.data.db.MapStyleMode
import org.json.JSONArray
import org.json.JSONObject

object MapStyleBuilder {

    /**
     * Generates a complete offline MapLibre Style JSON binding all Protomaps/OpenMapTiles
     * PMTiles vector source layers (place, boundary, water, transportation, transportation_name, poi)
     * with `["coalesce", ["get", "name:en"], ["get", "name"]]`.
     * When [pmtilesHttpUrl] is null, builds a crisp offline base canvas without external tiles.
     */
    fun buildStyleJson(
        pmtilesHttpUrl: String?,
        styleMode: MapStyleMode,
        labelDensity: LabelDensity
    ): String {
        val isNight = styleMode == MapStyleMode.NIGHT_OUTAGE
        val bgColor = if (isNight) "#0B111E" else "#F4F7FB"
        val waterColor = if (isNight) "#0E2942" else "#80D8FF"
        val landuseColor = if (isNight) "#101B2D" else "#E2EFE4"
        val roadMajorColor = if (isNight) "#263652" else "#FFFFFF"
        val roadMajorCasing = if (isNight) "#162033" else "#94A3B8"
        val roadMinorColor = if (isNight) "#1A263D" else "#E2E8F0"
        val boundaryColor = if (isNight) "#3B527A" else "#64748B"
        val textColor = if (isNight) "#F1F5F9" else "#0F172A"
        val textSubtleColor = if (isNight) "#CBD5E1" else "#334155"
        val haloColor = if (isNight) "#0B111E" else "#FFFFFF"

        val root = JSONObject()
        root.put("version", 8)
        root.put("name", "FiberTrace-${styleMode.name}")

        val sources = JSONObject()
        if (!pmtilesHttpUrl.isNullOrBlank()) {
            val vectorSource = JSONObject().apply {
                put("type", "vector")
                put("url", "pmtiles://$pmtilesHttpUrl")
            }
            sources.put("offline_pmtiles", vectorSource)
        }
        root.put("sources", sources)

        val layers = JSONArray()

        // Background layer
        layers.put(
            JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", bgColor))
            }
        )

        if (!pmtilesHttpUrl.isNullOrBlank()) {
            val nameExpr = JSONArray().apply {
                put("coalesce")
                put(JSONArray().apply { put("get"); put("name:en") })
                put(JSONArray().apply { put("get"); put("name") })
            }

            // Landuse / Parks
            layers.put(
                JSONObject().apply {
                    put("id", "landuse-base")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "landuse")
                    put("paint", JSONObject().apply {
                        put("fill-color", landuseColor)
                        put("fill-opacity", if (isNight) 0.45 else 0.6)
                    })
                }
            )

            // Water polygons
            layers.put(
                JSONObject().apply {
                    put("id", "water-fill")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "water")
                    put("paint", JSONObject().put("fill-color", waterColor))
                }
            )

            // Buildings
            layers.put(
                JSONObject().apply {
                    put("id", "building-fill")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "building")
                    put("minzoom", 14)
                    put("paint", JSONObject().apply {
                        put("fill-color", if (isNight) "#162135" else "#DDE5EF")
                        put("fill-opacity", 0.7)
                    })
                }
            )

            // Administrative Boundaries (Barangay / Town / Province)
            layers.put(
                JSONObject().apply {
                    put("id", "boundary-line")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "boundary")
                    put("paint", JSONObject().apply {
                        put("line-color", boundaryColor)
                        put("line-width", 1.2)
                        put("line-dasharray", JSONArray().apply { put(4); put(3) })
                    })
                }
            )

            // Minor roads
            layers.put(
                JSONObject().apply {
                    put("id", "roads-minor")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("minzoom", 12)
                    put("paint", JSONObject().apply {
                        put("line-color", roadMinorColor)
                        put("line-width", 1.5)
                    })
                }
            )

            // Major roads casing + core
            layers.put(
                JSONObject().apply {
                    put("id", "roads-major-casing")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("filter", JSONArray().apply {
                        put("in")
                        put(JSONArray().apply { put("get"); put("class") })
                        put(JSONArray().apply {
                            put("motorway"); put("trunk"); put("primary"); put("secondary"); put("tertiary")
                        })
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorCasing)
                        put("line-width", 4.5)
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "roads-major")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("filter", JSONArray().apply {
                        put("in")
                        put(JSONArray().apply { put("get"); put("class") })
                        put(JSONArray().apply {
                            put("motorway"); put("trunk"); put("primary"); put("secondary"); put("tertiary")
                        })
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorColor)
                        put("line-width", 2.8)
                    })
                }
            )

            // Road names (shown in ALL label density)
            if (labelDensity == LabelDensity.ALL) {
                layers.put(
                    JSONObject().apply {
                        put("id", "road-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "transportation_name")
                        put("minzoom", 13)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("symbol-placement", "line")
                            put("text-size", 11)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", textSubtleColor)
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.8)
                        })
                    }
                )

                // Water labels
                layers.put(
                    JSONObject().apply {
                        put("id", "water-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "water")
                        put("minzoom", 12)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-size", 11)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", if (isNight) "#7DD3FC" else "#0369A1")
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.5)
                        })
                    }
                )

                // POI Landmarks
                layers.put(
                    JSONObject().apply {
                        put("id", "poi-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "poi")
                        put("minzoom", 14)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-size", 11)
                            put("text-optional", true)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", textSubtleColor)
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.6)
                        })
                    }
                )
            }

            // Place Labels (Towns, Barangays, Sitios)
            layers.put(
                JSONObject().apply {
                    put("id", "place-labels")
                    put("type", "symbol")
                    put("source", "offline_pmtiles")
                    put("source-layer", "place")
                    if (labelDensity == LabelDensity.MINIMAL) {
                        put("filter", JSONArray().apply {
                            put("in")
                            put(JSONArray().apply { put("get"); put("class") })
                            put(JSONArray().apply { put("city"); put("town"); put("village") })
                        })
                    }
                    put("layout", JSONObject().apply {
                        put("text-field", nameExpr)
                        put("text-size", 13)
                        put("text-max-width", 8)
                    })
                    put("paint", JSONObject().apply {
                        put("text-color", textColor)
                        put("text-halo-color", haloColor)
                        put("text-halo-width", 2.2)
                    })
                }
            )
        }

        root.put("layers", layers)
        return root.toString()
    }
}
