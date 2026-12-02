package com.example.map

import com.example.data.db.LabelDensity
import com.example.data.db.MapStyleMode
import org.json.JSONArray
import org.json.JSONObject

object MapStyleBuilder {

    /**
     * Generates a complete offline MapLibre Style JSON supporting BOTH Protomaps v4 basemaps
     * (earth, landcover, landuse, water, boundaries, roads, buildings, places, pois) and
     * OpenMapTiles schemas (landuse, water, waterway, boundary, transportation, transportation_name,
     * building, poi, place), bound to localhost offline SDF glyphs.
     */
    fun buildStyleJson(
        pmtilesHttpUrl: String?,
        glyphsUrlTemplate: String?,
        styleMode: MapStyleMode,
        labelDensity: LabelDensity
    ): String {
        val isNight = styleMode == MapStyleMode.NIGHT_OUTAGE
        val bgColor = if (isNight) "#0B111E" else "#EAEFF5"
        val earthColor = if (isNight) "#101A2C" else "#F2F5F8"
        val landcoverWoodColor = if (isNight) "#13262B" else "#DCECD9"
        val landuseColor = if (isNight) "#162439" else "#E5EFE6"
        val landuseUrbanColor = if (isNight) "#19263D" else "#E6EAF0"
        val waterColor = if (isNight) "#0D3D6B" else "#74BDF7"
        val buildingColor = if (isNight) "#1E2D47" else "#D5DFEC"
        val roadHighwayColor = if (isNight) "#60A5FA" else "#FCD34D"
        val roadHighwayCasing = if (isNight) "#1E3A8A" else "#D97706"
        val roadMajorColor = if (isNight) "#476696" else "#FFFFFF"
        val roadMajorCasing = if (isNight) "#0D1524" else "#94A3B8"
        val roadMinorColor = if (isNight) "#2B3E5E" else "#DCE4EE"
        val boundaryRegionColor = if (isNight) "#7DA4E0" else "#334155"
        val boundaryCountyColor = if (isNight) "#4A6694" else "#64748B"
        val textColor = if (isNight) "#F8FAFC" else "#0F172A"
        val textSubtleColor = if (isNight) "#CBD5E1" else "#334155"
        val haloColor = if (isNight) "#0B111E" else "#FFFFFF"

        val root = JSONObject()
        root.put("version", 8)
        root.put("name", "FiberTrace-${styleMode.name}")
        if (!glyphsUrlTemplate.isNullOrBlank()) {
            root.put("glyphs", glyphsUrlTemplate)
        }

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
            val roadNameExpr = JSONArray().apply {
                put("coalesce")
                put(JSONArray().apply { put("get"); put("name:en") })
                put(JSONArray().apply { put("get"); put("name") })
                put(JSONArray().apply { put("get"); put("ref") })
            }
            val defaultFont = JSONArray().apply { put("Noto Sans Regular") }

            // Protomaps earth landmass polygon
            layers.put(
                JSONObject().apply {
                    put("id", "earth-base")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "earth")
                    put("paint", JSONObject().apply {
                        put("fill-color", earthColor)
                    })
                }
            )

            // Protomaps landcover (forests, woods, grassland, farmland)
            layers.put(
                JSONObject().apply {
                    put("id", "landcover-base")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "landcover")
                    put("paint", JSONObject().apply {
                        put("fill-color", landcoverWoodColor)
                        put("fill-opacity", if (isNight) 0.55 else 0.7)
                    })
                }
            )

            // Landuse polygons (both OpenMapTiles & Protomaps)
            layers.put(
                JSONObject().apply {
                    put("id", "landuse-base")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "landuse")
                    put("paint", JSONObject().apply {
                        put(
                            "fill-color",
                            JSONArray().apply {
                                put("match")
                                put(JSONArray().apply { put("get"); put("kind") })
                                put(JSONArray().apply { put("residential"); put("commercial"); put("industrial") })
                                put(landuseUrbanColor)
                                put(landuseColor)
                            }
                        )
                        put("fill-opacity", if (isNight) 0.72 else 0.8)
                    })
                }
            )

            // Water polygons (ocean, lakes, Agusan Marsh, reservoirs)
            layers.put(
                JSONObject().apply {
                    put("id", "water-fill")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "water")
                    put("filter", JSONArray().apply {
                        put("==")
                        put(JSONArray().apply { put("geometry-type") })
                        put("Polygon")
                    })
                    put("paint", JSONObject().apply {
                        put("fill-color", waterColor)
                        put("fill-opacity", 0.92)
                    })
                }
            )

            // Rivers & streams stored as LineString inside water layer (Protomaps & custom)
            layers.put(
                JSONObject().apply {
                    put("id", "water-line")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "water")
                    put("filter", JSONArray().apply {
                        put("==")
                        put(JSONArray().apply { put("geometry-type") })
                        put("LineString")
                    })
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", waterColor)
                        put("line-width", 2.2)
                    })
                }
            )

            // OpenMapTiles waterway LineStrings
            layers.put(
                JSONObject().apply {
                    put("id", "waterway-line")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "waterway")
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", waterColor)
                        put("line-width", 2.0)
                    })
                }
            )

            // Buildings (Protomaps `buildings` + OpenMapTiles `building`)
            layers.put(
                JSONObject().apply {
                    put("id", "pm-buildings-fill")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "buildings")
                    put("minzoom", 12)
                    put("paint", JSONObject().apply {
                        put("fill-color", buildingColor)
                        put("fill-opacity", 0.78)
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "building-fill")
                    put("type", "fill")
                    put("source", "offline_pmtiles")
                    put("source-layer", "building")
                    put("minzoom", 13)
                    put("paint", JSONObject().apply {
                        put("fill-color", buildingColor)
                        put("fill-opacity", 0.78)
                    })
                }
            )

            // Protomaps Municipal / County boundaries
            layers.put(
                JSONObject().apply {
                    put("id", "boundaries-county")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "boundaries")
                    put("filter", JSONArray().apply {
                        put("match")
                        put(JSONArray().apply { put("get"); put("kind") })
                        put(JSONArray().apply { put("county"); put("locality") })
                        put(true)
                        put(false)
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", boundaryCountyColor)
                        put("line-width", 1.2)
                        put("line-dasharray", JSONArray().apply { put(3); put(2.5) })
                    })
                }
            )

            // Protomaps Province / Region & Country boundaries
            layers.put(
                JSONObject().apply {
                    put("id", "boundaries-region")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "boundaries")
                    put("filter", JSONArray().apply {
                        put("match")
                        put(JSONArray().apply { put("get"); put("kind") })
                        put(JSONArray().apply { put("country"); put("region"); put("macroregion") })
                        put(true)
                        put(false)
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", boundaryRegionColor)
                        put("line-width", 2.2)
                        put("line-dasharray", JSONArray().apply { put(5); put(2.5) })
                    })
                }
            )

            // OpenMapTiles Administrative Boundaries
            layers.put(
                JSONObject().apply {
                    put("id", "boundary-line")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "boundary")
                    put("paint", JSONObject().apply {
                        put("line-color", boundaryRegionColor)
                        put("line-width", 1.8)
                        put("line-dasharray", JSONArray().apply { put(4); put(2.5) })
                    })
                }
            )

            // --- Protomaps Roads (`roads` layer) ---
            val pmMinorFilter = JSONArray().apply {
                put("match")
                put(JSONArray().apply { put("get"); put("kind") })
                put(JSONArray().apply { put("minor_road"); put("path"); put("rail"); put("ferry") })
                put(true)
                put(false)
            }
            val pmMediumFilter = JSONArray().apply {
                put("==")
                put(JSONArray().apply { put("get"); put("kind") })
                put("medium_road")
            }
            val pmMajorFilter = JSONArray().apply {
                put("match")
                put(JSONArray().apply { put("get"); put("kind") })
                put(JSONArray().apply { put("highway"); put("major_road") })
                put(true)
                put(false)
            }

            layers.put(
                JSONObject().apply {
                    put("id", "pm-roads-minor")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "roads")
                    put("filter", pmMinorFilter)
                    put("minzoom", 10)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMinorColor)
                        put("line-width", zoomLineWidth(10 to 0.9, 13 to 1.8, 17 to 4.5))
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "pm-roads-medium-casing")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "roads")
                    put("filter", pmMediumFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorCasing)
                        put("line-width", zoomLineWidth(9 to 2.2, 13 to 4.2, 17 to 7.5))
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "pm-roads-medium")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "roads")
                    put("filter", pmMediumFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorColor)
                        put("line-width", zoomLineWidth(9 to 1.2, 13 to 2.6, 17 to 5.2))
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "pm-roads-major-casing")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "roads")
                    put("filter", pmMajorFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadHighwayCasing)
                        put("line-width", zoomLineWidth(8 to 3.4, 13 to 6.2, 17 to 10.5))
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "pm-roads-major")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "roads")
                    put("filter", pmMajorFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadHighwayColor)
                        put("line-width", zoomLineWidth(8 to 1.8, 13 to 3.8, 17 to 7.2))
                    })
                }
            )

            // --- OpenMapTiles Roads (`transportation` layer) ---
            layers.put(
                JSONObject().apply {
                    put("id", "roads-minor")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("minzoom", 12)
                    put("paint", JSONObject().apply {
                        put("line-color", roadMinorColor)
                        put("line-width", 1.8)
                    })
                }
            )

            val majorClassFilter = JSONArray().apply {
                put("match")
                put(JSONArray().apply { put("get"); put("class") })
                put(JSONArray().apply {
                    put("motorway"); put("trunk"); put("primary"); put("secondary"); put("tertiary")
                })
                put(true)
                put(false)
            }

            layers.put(
                JSONObject().apply {
                    put("id", "roads-major-casing")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("filter", majorClassFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorCasing)
                        put("line-width", 5.2)
                    })
                }
            )
            layers.put(
                JSONObject().apply {
                    put("id", "roads-major")
                    put("type", "line")
                    put("source", "offline_pmtiles")
                    put("source-layer", "transportation")
                    put("filter", majorClassFilter)
                    put("layout", JSONObject().apply {
                        put("line-cap", "round")
                        put("line-join", "round")
                    })
                    put("paint", JSONObject().apply {
                        put("line-color", roadMajorColor)
                        put("line-width", 3.2)
                    })
                }
            )

            if (labelDensity == LabelDensity.ALL) {
                layers.put(
                    JSONObject().apply {
                        put("id", "pm-road-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "roads")
                        put("minzoom", 10)
                        put("layout", JSONObject().apply {
                            put("text-field", roadNameExpr)
                            put("text-font", defaultFont)
                            put("symbol-placement", "line")
                            put("symbol-spacing", 240)
                            put("text-size", zoomLineWidth(10 to 10.5, 14 to 12.5))
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", textSubtleColor)
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.8)
                        })
                    }
                )

                layers.put(
                    JSONObject().apply {
                        put("id", "road-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "transportation_name")
                        put("minzoom", 10)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-font", defaultFont)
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

                layers.put(
                    JSONObject().apply {
                        put("id", "water-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "water")
                        put("minzoom", 9)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-font", defaultFont)
                            put("text-size", 11)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", if (isNight) "#7DD3FC" else "#0369A1")
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.6)
                        })
                    }
                )

                layers.put(
                    JSONObject().apply {
                        put("id", "pm-poi-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "pois")
                        put("minzoom", 12)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-font", defaultFont)
                            put("text-size", 10.5)
                            put("text-optional", true)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", textSubtleColor)
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 1.6)
                        })
                    }
                )

                layers.put(
                    JSONObject().apply {
                        put("id", "poi-labels")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "poi")
                        put("minzoom", 11)
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-font", defaultFont)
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

                // Protomaps Puroks, Sitios, Hamlets & Subdivisions (detailed area names)
                layers.put(
                    JSONObject().apply {
                        put("id", "pm-place-puroks")
                        put("type", "symbol")
                        put("source", "offline_pmtiles")
                        put("source-layer", "places")
                        put("minzoom", 11)
                        put("filter", JSONArray().apply {
                            put("match")
                            put(JSONArray().apply { put("get"); put("kind_detail") })
                            put(JSONArray().apply {
                                put("neighbourhood"); put("hamlet"); put("isolated_dwelling"); put("locality"); put("farm")
                            })
                            put(true)
                            put(false)
                        })
                        put("layout", JSONObject().apply {
                            put("text-field", nameExpr)
                            put("text-font", defaultFont)
                            put("text-size", zoomLineWidth(11 to 10.5, 14 to 12.5))
                            put("text-max-width", 8)
                            put("text-padding", 2)
                        })
                        put("paint", JSONObject().apply {
                            put("text-color", textSubtleColor)
                            put("text-halo-color", haloColor)
                            put("text-halo-width", 2.0)
                        })
                    }
                )
            }

            // Protomaps Barangays & Quarters
            layers.put(
                JSONObject().apply {
                    put("id", "pm-place-barangays")
                    put("type", "symbol")
                    put("source", "offline_pmtiles")
                    put("source-layer", "places")
                    put("minzoom", 9)
                    put("filter", JSONArray().apply {
                        put("match")
                        put(JSONArray().apply { put("get"); put("kind_detail") })
                        put(JSONArray().apply { put("village"); put("quarter"); put("suburb") })
                        put(true)
                        put(false)
                    })
                    put("layout", JSONObject().apply {
                        put("text-field", nameExpr)
                        put("text-font", defaultFont)
                        put("text-size", zoomLineWidth(9 to 11.5, 13 to 13.5))
                        put("text-max-width", 8)
                        put("text-padding", 2)
                    })
                    put("paint", JSONObject().apply {
                        put("text-color", textColor)
                        put("text-halo-color", haloColor)
                        put("text-halo-width", 2.1)
                    })
                }
            )

            // Protomaps Cities & Municipalities (placed last for top collision priority)
            layers.put(
                JSONObject().apply {
                    put("id", "pm-place-labels")
                    put("type", "symbol")
                    put("source", "offline_pmtiles")
                    put("source-layer", "places")
                    put("filter", JSONArray().apply {
                        put("match")
                        put(JSONArray().apply { put("get"); put("kind_detail") })
                        put(JSONArray().apply { put("city"); put("town") })
                        put(true)
                        put(false)
                    })
                    put("layout", JSONObject().apply {
                        put("text-field", nameExpr)
                        put("text-font", defaultFont)
                        put("text-size", zoomLineWidth(8 to 13.0, 11 to 15.5, 14 to 17.5))
                        put("text-max-width", 9)
                        put("text-padding", 4)
                    })
                    put("paint", JSONObject().apply {
                        put("text-color", textColor)
                        put("text-halo-color", haloColor)
                        put("text-halo-width", 2.4)
                    })
                }
            )

            // OpenMapTiles Place Labels
            layers.put(
                JSONObject().apply {
                    put("id", "place-labels")
                    put("type", "symbol")
                    put("source", "offline_pmtiles")
                    put("source-layer", "place")
                    if (labelDensity == LabelDensity.MINIMAL) {
                        put("filter", JSONArray().apply {
                            put("match")
                            put(JSONArray().apply { put("get"); put("class") })
                            put(JSONArray().apply { put("city"); put("town"); put("village") })
                            put(true)
                            put(false)
                        })
                    }
                    put("layout", JSONObject().apply {
                        put("text-field", nameExpr)
                        put("text-font", defaultFont)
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

    private fun zoomLineWidth(vararg stops: Pair<Int, Double>): JSONArray {
        return JSONArray().apply {
            put("interpolate")
            put(JSONArray().apply { put("linear") })
            put(JSONArray().apply { put("zoom") })
            stops.forEach { (z, w) ->
                put(z)
                put(w)
            }
        }
    }
}
