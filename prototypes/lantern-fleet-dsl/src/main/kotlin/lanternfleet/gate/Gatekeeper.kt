package lanternfleet.gate

import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.cli.extensionsStorage
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.*
import java.io.File

/** Each rank unlocks more of real Kotlin. Everything not unlocked is rejected before compiling. */
enum class Rank(val unlocks: Set<String>, val names: Set<String>) {
    Cadet(
        unlocks = emptySet(),
        names = setOf(
            "asteroid", "rows", "legend", "means", "flight", "go", "mine", "jam", "rewrite", "hold",
            "wormhole", "share", "at", "coins", "gems", "ore", "drydock", "scenario", "given", "fly", "then",
            "shouldBe", "shouldBeAtLeast", "publish", "to", "planet", "escaped", "oreLost", "coinsKept",
            "North", "South", "East", "West", "Harbor", "Safe", "Hit",
            "Open", "Rock", "Ore", "Coin", "Gem", "Wormhole", "Grabbot",
        ),
    ),
    Pilot(setOf("repeat"), setOf("repeat")),
    Navigator(setOf("if", "when", "compare", "logic"), setOf("look", "onSight", "turnsLeft", "Ally", "Edge", "Ship")),
    Captain(setOf("functions", "mission"), setOf("mission", "target", "plan", "doneWhen", "Flight")),
    Engineer(
        setOf("while", "for", "ranges", "math", "import", "strings"),
        setOf(
            "Random", "dice", "nextBoolean", "nextInt", "List", "String", "CharArray", "Asteroid", "Int",
            "factory", "acquire", "replicate", "planetsAreSafe", "enoughForEveryone",
            "planetLost", "planetHealth", "releaseChecks", "filterNot", "passed", "emptyList", "it",
            "stopWhen", "harborOre", "job", "Repair", "Guard", "using", "grabbotsRewritten", "oreDelivered",
        ),
    );

    val allUnlocks: Set<String> get() = entries.filter { it <= this }.flatMap { it.unlocks }.toSet()
    val allNames: Set<String> get() = entries.filter { it <= this }.flatMap { it.names }.toSet()
}

data class Violation(val line: Int, val message: String)

class Gatekeeper {
    private val environment = KotlinCoreEnvironment.createForProduction(
        Disposer.newDisposable(),
        CompilerConfiguration().apply { extensionsStorage = CompilerPluginRegistrar.ExtensionStorage() },
        EnvironmentConfigFiles.JVM_CONFIG_FILES,
    )
    private val factory = KtPsiFactory(environment.project, markGenerated = false)

    fun declaredNames(source: String): Set<String> = buildSet {
        factory.createFile("Mission.kt", source).accept(object : KtTreeVisitorVoid() {
            override fun visitNamedDeclaration(declaration: KtNamedDeclaration) {
                declaration.name?.let(::add); super.visitNamedDeclaration(declaration)
            }
        })
    }

    /** [known] holds names the kid declared in their other mission files. */
    fun check(source: String, rank: Rank, known: Set<String> = emptySet()): List<Violation> {
        val file = factory.createFile("Mission.kt", source)
        fun lineOf(e: PsiElement) = source.take(e.textRange.startOffset).count { it == '\n' } + 1

        val unlocked = rank.allUnlocks
        val declared = known + declaredNames(source)

        val violations = mutableListOf<Violation>()
        fun needs(feature: String, e: PsiElement, what: String) {
            if (feature !in unlocked) {
                val at = Rank.entries.first { feature in it.unlocks }
                violations += Violation(lineOf(e), "$what unlocks at ${at.name} rank.")
            }
        }
        fun banned(e: PsiElement, what: String) { violations += Violation(lineOf(e), "$what isn't part of the Lantern Fleet language.") }

        file.accept(object : KtTreeVisitorVoid() {
            override fun visitImportDirective(d: KtImportDirective) {
                needs("import", d, "import")
                if (d.importPath?.pathStr != "kotlin.random.Random") banned(d, "import ${d.importPath?.pathStr}")
            }
            override fun visitIfExpression(e: KtIfExpression) { needs("if", e, "if"); super.visitIfExpression(e) }
            override fun visitWhenExpression(e: KtWhenExpression) { needs("when", e, "when"); super.visitWhenExpression(e) }
            override fun visitWhileExpression(e: KtWhileExpression) { needs("while", e, "A while loop"); super.visitWhileExpression(e) }
            override fun visitDoWhileExpression(e: KtDoWhileExpression) { needs("while", e, "A do-while loop"); super.visitDoWhileExpression(e) }
            override fun visitForExpression(e: KtForExpression) { needs("for", e, "A for loop"); super.visitForExpression(e) }
            override fun visitNamedFunction(f: KtNamedFunction) { needs("functions", f, "Naming your own maneuver (fun)"); super.visitNamedFunction(f) }
            override fun visitClassOrObject(c: KtClassOrObject) { banned(c, "Declaring a class or object") }
            override fun visitTryExpression(e: KtTryExpression) { banned(e, "try") }
            override fun visitThrowExpression(e: KtThrowExpression) { banned(e, "throw") }
            override fun visitAnnotationEntry(a: KtAnnotationEntry) { banned(a, "An annotation") }
            override fun visitTypeReference(t: KtTypeReference) {
                if (t.text.contains("dynamic")) banned(t, "The dynamic type")
                super.visitTypeReference(t)
            }
            override fun visitProperty(p: KtProperty) {
                if (p.isVar) banned(p, "var (use val)")
                super.visitProperty(p)
            }
            override fun visitBinaryExpression(e: KtBinaryExpression) {
                when (e.operationToken.toString()) {
                    "LT", "GT", "LTEQ", "GTEQ", "EQEQ", "EXCLEQ" -> needs("compare", e, "Comparing with ${e.operationReference.text}")
                    "ANDAND", "OROR" -> needs("logic", e, "Combining checks with ${e.operationReference.text}")
                    "RANGE", "RANGE_UNTIL" -> needs("ranges", e, "A range")
                    "PLUS", "MINUS", "MUL", "DIV", "PERC" -> needs("math", e, "Math with ${e.operationReference.text}")
                }
                super.visitBinaryExpression(e)
            }
            override fun visitStringTemplateExpression(e: KtStringTemplateExpression) {
                if (e.hasInterpolation()) needs("strings", e, "A string template")
                super.visitStringTemplateExpression(e)
            }
            override fun visitCallExpression(e: KtCallExpression) {
                val name = e.calleeExpression?.text
                if (name == "js") banned(e, "js(...)")
                if (name == "repeat") {
                    val count = e.valueArguments.firstOrNull()?.getArgumentExpression()
                    val n = (count as? KtConstantExpression)?.text?.toIntOrNull()
                    if (rank < Rank.Engineer && (n == null || n > 20)) violations += Violation(lineOf(e), "repeat needs a plain number up to 20.")
                }
                super.visitCallExpression(e)
            }
            override fun visitSimpleNameExpression(e: KtSimpleNameExpression) {
                val name = e.getReferencedName()
                // Operators like < and && are checked above; only infix words like `means` are names.
                if (e is KtOperationReferenceExpression && e.operationSignTokenType != null) return
                if (name == "js") return
                if (e.parent is KtImportDirective || e.parent?.parent is KtImportDirective || e.parent is KtPackageDirective || e.parent?.parent is KtPackageDirective) return
                if (name !in rank.allNames && name !in declared) {
                    val unlocksAt = Rank.entries.firstOrNull { name in it.names }
                    violations += Violation(
                        lineOf(e),
                        if (unlocksAt != null) "$name unlocks at ${unlocksAt.name} rank." else "I don't know \"$name\". Check the spelling?",
                    )
                }
            }
        })
        return violations.distinct().sortedBy { it.line }
    }
}

fun runGate(args: Array<String>) {
    val gate = Gatekeeper()
    val known = args.flatMap { gate.declaredNames(File(it.substringBefore("@")).readText()) }.toSet()
    for (arg in args) {
        val (path, rankName) = arg.split("@")
        val rank = Rank.valueOf(rankName)
        val violations = gate.check(File(path).readText(), rank, known)
        println("GATE ${File(path).name} at ${rank.name}: ${if (violations.isEmpty()) "cleared for compile" else "${violations.size} problem(s)"}")
        violations.forEach { println("  line ${it.line}: ${it.message}") }
    }
}
