"""Editorial routing only. Risk never determines a portion or treatment."""
IYCF = "https://www.who.int/news-room/fact-sheets/detail/infant-and-young-child-feeding"
NIN = "https://www.nin.res.in/dietaryguidelines/pdfjs/locale/DGI07052024P.pdf#page=45"

# These translations and choices of topic are drafts, not source quotations.
DRAFTS = (
    ("milk", 0, 5, IYCF, ("Early feeding", "Ask your health worker about exclusive breastfeeding for the first six months."),
     ("शुरुआती आहार", "पहले छह महीने केवल स्तनपान के बारे में स्वास्थ्यकर्मी से बात करें।")),
    ("texture", 6, 23, NIN, ("Food texture", "Introduce soft, mashed foods and gradually vary the texture as feeding skills develop."),
     ("भोजन की बनावट", "नरम, मसला हुआ भोजन दें। बच्चे के खाने की क्षमता के अनुसार धीरे-धीरे बनावट बदलें।")),
    ("responsive", 6, 23, IYCF, ("Mealtimes", "Feed patiently. Encourage your child without forcing them to eat."),
     ("भोजन का समय", "धैर्य से खिलाएँ। बच्चे को प्रोत्साहित करें, जबरदस्ती न करें।")),
    ("support", 0, 71, IYCF, ("Feeding support", "Discuss feeding concerns with your health worker."),
     ("आहार संबंधी सहायता", "खानपान से जुड़ी चिंताओं पर स्वास्थ्यकर्मी से बात करें।")),
)


def topics(level):
    return {"low": ("milk", "texture", "responsive", "support"),
            "watch": ("support", "responsive", "milk", "texture"),
            "high": ("support",)}.get(level, ("support",))


def household_portion(food):
    # Display only the reviewed preparation's supplied household measure.
    if food.get("reviewed") is not True:
        return None
    labels = [food.get("portion_en"), food.get("portion_hi")]
    if not all(isinstance(x, str) and 0 < len(x.strip()) <= 100 for x in labels):
        return None
    return dict(en=labels[0].strip(), hi=labels[1].strip())
