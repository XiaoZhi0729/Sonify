# Vinyl textures

These selected textures come from the GZ Media vinyl visualizer library:
https://www.gzna.com/vinyl-visualizer/library/

The WebP files retain their original pixels and transparency. `catalog.json`
keeps each texture's original material colors in `originalColors` and two to
four representative pixel colors, with populations, in `colors`.

Representative colors were calculated offline from a 96-pixel sample of the
record annulus (radius 0.19–0.47 of the image width, alpha at least 192), excluding
the transparent label cutout and outer edge. A deterministic four-color median
cut followed by palette refinement supplies the pixel colors; clusters below
3% are omitted only after retaining at least two colors. The original material
colors are not treated as the average colors of the blended texture.

Runtime matching belongs to the player and runs only when vinyl artwork is
enabled. The shared cover palette retains its existing quantization results;
it does not load this catalog or choose a record. Selection uses minimum-cost
transport between color distributions, with HCT distance as the cost and actual
pixel proportions as capacities. Highlights and small accents cannot replace
the record's dominant body color. A primary-color term (weight 0.5) compares the
cover's existing seed with the record's largest pixel cluster, so secondary
texture colors cannot define the record's identity. Filename ordering breaks
exact ties.
It does not depend on random state, theme, playback position, or time.

The mini-player requests its own label and texture at thumbnail size. The
expanded player uses the thumbnail while its larger record loads. Both share
the palette match and rotation clock. Each texture is decoded at the requested
size before tinting, and tinted textures are cached across song changes.

Rendering applies a small RGB offset derived from bounded HCT adjustments
(hue ±6°, chroma ±4, tone ±3), capped at ±10 per RGB channel. This preserves
texture detail and alpha; it is not a per-pixel HCT conversion.
