# Week 7: food mapping and age target evidence

## Status

This is a desk-based source review, not clinical sign-off. Neither the 26 research candidates nor their nutrients are validated for BalMitr's local foods. The existing API remains unavailable for real-child food recommendations. NIN's response supplied by the user does not authorize IFCT product use; do not import IFCT data.

The user successfully extracted 22 SR Legacy candidate records and two additional candidates (semolina and amaranth leaves). The extractor supplies the full USDA description, per-100g amounts, nutrient IDs and units, release and checksums. All mappings are unreviewed. The two further candidates below have not been extracted yet.

## Food-specific assessment

| Local entry | Evidence and uncertainty |
| --- | --- |
| Rice, jowar, moong dal, masoor dal, toor dal, chana dal | Candidate source descriptions identify raw grain or raw mature legumes. Raw values cannot be treated as values per 100 g of cooked food; split, peeled and local varieties also may differ. |
| Milk and curd | Candidates describe a specific whole cow milk and a plain whole-milk yogurt; local milk and dahi may differ in species, fat, fortification and processing. |
| Egg | Candidate is raw whole egg; prepared food differs. |
| Spinach, carrot, pumpkin, potato, sweet potato and tomato | Candidate descriptions are raw produce; cooking, water content, skin and varieties matter. |
| Banana, papaya, mango, guava and orange | Candidates identify raw fruits; variety, ripeness and edible portion need verification. |
| Sesame powder and ghee | Candidates are whole dried sesame seeds and anhydrous butter oil. Powdering, roasting or actual ghee processing may differ. |
| Suji and amaranth leaves | Additional candidates are unenriched semolina and raw amaranth leaves; local varieties, processing and preparation remain unverified. |
| Chapati/roti | SR Legacy ID 171844 describes commercially prepared plain chapati or roti. It is a candidate, not an established match for a local homemade recipe. |
| Groundnut paste/powder | SR Legacy ID 172430 describes raw whole peanuts. It is not a finished paste or powder; composition, processing and safe texture cannot be assumed. |
| Broken wheat, ragi, bajra, poha, kala chana, paneer, methi leaves, bottle gourd, edible oil | No sufficiently specific match established. Generic bulgur, millet, chickpeas, fenugreek seeds and unspecified vegetable oils must not be silently substituted. |

Food descriptions are from the user's USDA SR Legacy April 2018 download. USDA explains that [FoodData Central data are public domain and published under CC0](https://fdc.nal.usda.gov/), and its [Foundation Foods documentation](https://fdc.nal.usda.gov/Foundation_Foods_Documentation/) describes food-level and sample metadata. Data availability does not prove local food equivalence.

## Requirements and intake evidence

- The official [ICMR-NIN RDA/EAR report page](https://www.nin.res.in/RDA_Full_Report_2024.html) identifies the Indian reference report. The [FSSAI summary](https://fssai.gov.in/upload/advisories/2022/03/62414c50d2342Direction_RDA_03_02_2022.pdf) has infant and child age categories and nutrient columns. It is a source to verify against the full report, not an authorization to redistribute values or an individual prescription. No targets are bundled.
- [ICMR-NIN's dietary guidelines](https://nin.res.in/dietaryguidelines/pdfjs/locale/DGI07052024P.pdf) discuss EAR, RDA and upper limits as distinct concepts. A target table must record the metric, population, source, units, age boundary conventions and permitted use; these are not interchangeable.
- [WHO complementary-feeding guidance](https://www.who.int/publications/i/item/9789240081864) addresses foods in addition to milk for ages 6–23 months. A solid-food log alone cannot establish total intake or the contribution of breast milk or formula. Intake unknowns must not be silently treated as zero.
- Allergy status, ingredient composition, preparation, serving size, concurrent foods and relevant medical conditions require an explicit, reliable collection and verification process. An empty list must not be presented as evidence that no allergy exists. WHO's [infant feeding guidance](https://www.who.int/news-room/fact-sheets/detail/infant-and-young-child-feeding/) also discusses age-appropriate consistency and feeding.

Source research does not replace qualified review of food equivalence, infant feeding or individual clinical needs. No reviewer has signed off and no real-child guidance or adequacy claim is enabled by this work.
