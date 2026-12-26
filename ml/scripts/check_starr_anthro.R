# Independent software comparison only. Never print individual measurements.
args <- commandArgs(trailingOnly = TRUE)
stopifnot(length(args) == 1L)
x <- read.csv(args[1], stringsAsFactors = FALSE)
stopifnot(nrow(x) > 0, !anyNA(x))
ref <- anthro::anthro_zscores(sex = x$sex, age = x$days, is_age_in_month = FALSE,
                             weight = x$weight, lenhei = x$length_cm, measure = x$measure,
                             oedema = rep("n", nrow(x)))
cat("WHO anthro", as.character(packageVersion("anthro")), "rows", nrow(x), "\n")
mapping <- c(waz = "zwei", haz = "zlen", whz = "zwfl")
failed <- FALSE
for (key in names(mapping)) {
    delta <- abs(x[[key]] - ref[[mapping[[key]]]])
    bad <- !is.finite(delta) | delta > 0.01
    cat(key, "missing or difference above 0.01:", sum(bad), "of", length(delta), "\n")
    failed <- failed || any(bad)
}
if (failed) stop("Inspect score differences before interpreting the research report.")
