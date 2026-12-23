package app.calstats.work

/** Локальный справочник популярных марок и моделей для подсказок при добавлении автомобиля. */
object CarCatalog {
    val makes: Map<String, List<String>> = linkedMapOf(
        "Lada" to listOf("Granta", "Vesta", "Niva", "Largus", "XRAY"),
        "Toyota" to listOf("Camry", "Corolla", "RAV4", "Land Cruiser", "Highlander"),
        "Kia" to listOf("Rio", "Ceed", "Sportage", "Sorento", "K5"),
        "Hyundai" to listOf("Solaris", "Creta", "Tucson", "Santa Fe", "Elantra"),
        "Volkswagen" to listOf("Polo", "Tiguan", "Passat", "Golf", "Teramont"),
        "Skoda" to listOf("Octavia", "Rapid", "Kodiaq", "Karoq", "Superb"),
        "BMW" to listOf("3 Series", "5 Series", "X3", "X5", "X1"),
        "Mercedes-Benz" to listOf("C-Class", "E-Class", "GLC", "GLE", "S-Class"),
        "Nissan" to listOf("Qashqai", "X-Trail", "Almera", "Juke", "Murano"),
        "Renault" to listOf("Logan", "Duster", "Sandero", "Kaptur", "Arkana"),
        "Mazda" to listOf("3", "6", "CX-5", "CX-9", "MX-5"),
        "Mitsubishi" to listOf("Outlander", "ASX", "Pajero", "Eclipse Cross"),
        "Ford" to listOf("Focus", "Mondeo", "Kuga", "Explorer", "Transit"),
        "Haval" to listOf("Jolion", "Dargo", "F7", "H9"),
        "Chery" to listOf("Tiggo 4", "Tiggo 7 Pro", "Tiggo 8 Pro", "Arrizo 8"),
        "Geely" to listOf("Coolray", "Atlas Pro", "Monjaro", "Tugella"),
        "Tesla" to listOf("Model 3", "Model Y", "Model S", "Model X"),
        "Zeekr" to listOf("001", "X", "007", "009"),
        "Omoda" to listOf("C5", "S5", "C5 GT"),
        "Changan" to listOf("CS35 Plus", "CS55 Plus", "UNI-K", "Lamore"),
    )
}
