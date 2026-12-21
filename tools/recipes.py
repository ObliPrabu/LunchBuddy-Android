#!/usr/bin/env python3
"""The one list of foods and meals. Edit it here, then run this script:
it rewrites LunchData.kt (Android) and LunchData.swift (iOS) so both apps match.
Pass the iOS project folder as the first argument if it is not in the usual place."""
import pathlib, sys

# id: (name, group, allergens, kind, emoji). kind: plant, animal (dairy/egg), meat or fish.
FOODS = {
    "bread": ("Bread", "Grains", ["Gluten"], "plant", "🍞"),
    "tortilla": ("Tortilla", "Grains", ["Gluten"], "plant", "🫓"),
    "pasta": ("Pasta", "Grains", ["Gluten"], "plant", "🍝"),
    "rice": ("Rice", "Grains", [], "plant", "🍚"),
    "crackers": ("Crackers", "Grains", ["Gluten"], "plant", "🍘"),
    "oats": ("Oats", "Grains", ["Gluten"], "plant", "🥣"),
    "cereal": ("Cereal", "Grains", ["Gluten"], "plant", "🌾"),
    "potato": ("Potatoes", "Vegetables", [], "plant", "🥔"),
    "milk": ("Milk", "Protein & dairy", ["Dairy"], "animal", "🥛"),
    "cheese": ("Cheese", "Protein & dairy", ["Dairy"], "animal", "🧀"),
    "yogurt": ("Yogurt", "Protein & dairy", ["Dairy"], "animal", "🍨"),
    "egg": ("Eggs", "Protein & dairy", ["Egg"], "animal", "🥚"),
    "chicken": ("Cooked chicken", "Meat & seafood", [], "meat", "🍗"),
    "turkey": ("Turkey slices", "Meat & seafood", [], "meat", "🦃"),
    "salmon": ("Salmon", "Meat & seafood", ["Fish"], "fish", "🍣"),
    "shrimp": ("Shrimp", "Meat & seafood", ["Shellfish"], "fish", "🍤"),
    "beef": ("Ground beef", "Meat & seafood", [], "meat", "🥩"),
    "ham": ("Ham (pork)", "Meat & seafood", [], "meat", "🐖"),
    "tuna": ("Tuna", "Meat & seafood", ["Fish"], "fish", "🐟"),
    "beans": ("Beans", "Protein & dairy", [], "plant", "🫘"),
    "tofu": ("Tofu", "Protein & dairy", ["Soy"], "plant", "⬜"),
    "hummus": ("Hummus", "Protein & dairy", ["Sesame"], "plant", "🥣"),
    "peanutbutter": ("Peanut butter", "Protein & dairy", ["Peanut"], "plant", "🥜"),
    "cucumber": ("Cucumber", "Vegetables", [], "plant", "🥒"),
    "carrot": ("Carrots", "Vegetables", [], "plant", "🥕"),
    "tomato": ("Tomato", "Vegetables", [], "plant", "🍅"),
    "lettuce": ("Lettuce", "Vegetables", [], "plant", "🥬"),
    "corn": ("Corn", "Vegetables", [], "plant", "🌽"),
    "peas": ("Peas", "Vegetables", [], "plant", "🫛"),
    "avocado": ("Avocado", "Vegetables", [], "plant", "🥑"),
    "apple": ("Apple", "Fruit", [], "plant", "🍎"),
    "banana": ("Banana", "Fruit", [], "plant", "🍌"),
    "berries": ("Berries", "Fruit", [], "plant", "🫐"),
    "grapes": ("Grapes", "Fruit", [], "plant", "🍇"),
    "bacon": ("Bacon (pork)", "Meat & seafood", [], "meat", "🥓"),
    "sausage": ("Sausage", "Meat & seafood", ["Gluten"], "meat", "🌭"),
    "lamb": ("Lamb", "Meat & seafood", [], "meat", "🍖"),
    "whitefish": ("White fish", "Meat & seafood", ["Fish"], "fish", "🎣"),
    "crab": ("Crab", "Meat & seafood", ["Shellfish"], "fish", "🦀"),
    "creamcheese": ("Cream cheese", "Protein & dairy", ["Dairy"], "animal", "🧈"),
    "almondbutter": ("Almond butter", "Protein & dairy", ["Tree nuts"], "plant", "🌰"),
    "lentils": ("Lentils", "Protein & dairy", [], "plant", "🍲"),
    "chickpeas": ("Chickpeas", "Protein & dairy", [], "plant", "🟤"),
    "broccoli": ("Broccoli", "Vegetables", [], "plant", "🥦"),
    "spinach": ("Spinach", "Vegetables", [], "plant", "🌿"),
    "onion": ("Onion", "Vegetables", [], "plant", "🧅"),
    "pepper": ("Bell pepper", "Vegetables", [], "plant", "🫑"),
    "mushroom": ("Mushrooms", "Vegetables", [], "plant", "🍄"),
    "zucchini": ("Zucchini", "Vegetables", [], "plant", "🟢"),
    "sweetpotato": ("Sweet potato", "Vegetables", [], "plant", "🍠"),
    "olives": ("Olives", "Vegetables", [], "plant", "🫒"),
    "orange": ("Orange", "Fruit", [], "plant", "🍊"),
    "mango": ("Mango", "Fruit", [], "plant", "🥭"),
    "pineapple": ("Pineapple", "Fruit", [], "plant", "🍍"),
    "watermelon": ("Watermelon", "Fruit", [], "plant", "🍉"),
}

# Show the foods group by group, in this order.
GROUPS = ["Grains", "Meat & seafood", "Protein & dairy", "Vegetables", "Fruit"]
FOODS = dict(sorted(FOODS.items(), key=lambda item: GROUPS.index(item[1][1])))

# (name, foods needed, how to make it)
RECIPES = [
    ("Grilled cheese", ["bread", "cheese"], "Put cheese between two slices of bread and toast in a pan until golden and melted. Cool a little before serving."),
    ("Turkey roll-ups", ["tortilla", "turkey", "cheese"], "Lay turkey and cheese on the tortilla, roll it tight and slice into bite-size wheels."),
    ("Cheese quesadilla", ["tortilla", "cheese"], "Fill the tortilla with cheese, fold, and warm in a pan until melted. Cut into triangles."),
    ("Bean and cheese wrap", ["tortilla", "beans", "cheese"], "Warm the beans, spread on the tortilla, add cheese and roll up."),
    ("Chicken veggie wrap", ["tortilla", "chicken", "lettuce", "tomato"], "Fill the tortilla with chicken, shredded lettuce and chopped tomato, then roll."),
    ("Hummus veggie wrap", ["tortilla", "hummus", "cucumber", "carrot"], "Spread hummus, add thin sticks of cucumber and carrot, and roll."),
    ("Egg salad sandwich", ["bread", "egg", "lettuce"], "Hard-boil the egg, mash it with a fork and fill the sandwich with lettuce."),
    ("Tuna sandwich", ["bread", "tuna", "cucumber"], "Flake the drained tuna and layer it with cucumber slices."),
    ("Turkey sandwich", ["bread", "turkey", "lettuce"], "Layer turkey and lettuce between bread and cut into halves or shapes."),
    ("PB banana sandwich", ["bread", "peanutbutter", "banana"], "Spread a thin layer of peanut butter and add banana slices."),
    ("Apple dippers", ["apple", "peanutbutter"], "Cut the apple into thin slices and serve with a small cup of peanut butter."),
    ("Banana yogurt pops", ["banana", "yogurt"], "Slice the banana, spoon yogurt over it and chill until lunch."),
    ("Yogurt parfait", ["yogurt", "berries", "crackers"], "Layer yogurt and berries. Pack crushed crackers separately so they stay crunchy."),
    ("Mac and cheese with peas", ["pasta", "cheese", "peas"], "Cook the pasta, stir in cheese until melted and add the peas."),
    ("Pasta salad", ["pasta", "tomato", "cucumber", "cheese"], "Toss cooled pasta with chopped tomato, cucumber and cheese cubes."),
    ("Chicken fried rice", ["rice", "chicken", "peas", "carrot"], "Fry cooked rice with small pieces of chicken, peas and finely chopped carrot."),
    ("Egg fried rice", ["rice", "egg", "corn"], "Scramble the egg in a pan, add cooked rice and corn and stir until hot."),
    ("Rice and beans bowl", ["rice", "beans", "corn"], "Warm the rice, beans and corn and serve in a bowl."),
    ("Cracker stackers", ["crackers", "cheese", "turkey"], "Pack crackers, cheese squares and turkey so your kid can build little stacks."),
    ("Hummus snack box", ["hummus", "carrot", "cucumber", "crackers"], "Fill a box with hummus, veggie sticks and crackers."),
    ("Fruit and cheese box", ["grapes", "apple", "cheese", "crackers"], "Cut grapes into quarters lengthwise, slice the apple and pack with cheese and crackers."),
    ("Egg and veggie muffins", ["egg", "tomato", "cheese"], "Whisk eggs with chopped tomato and cheese, pour into a muffin tin and bake at 350°F (175°C) until set, about 20 minutes."),
    ("Avocado toast", ["bread", "avocado", "tomato"], "Toast the bread, mash avocado on top and add small pieces of tomato."),
    ("Avocado bean wrap", ["tortilla", "avocado", "beans", "corn"], "Mash the avocado onto the tortilla, add beans and corn and roll it up."),
    ("Tomato pasta", ["pasta", "tomato", "carrot"], "Cook the pasta. Simmer chopped tomato and grated carrot into a quick sauce and toss together."),
    ("Tofu fried rice", ["rice", "tofu", "peas", "carrot"], "Brown small cubes of tofu, then stir in cooked rice, peas and finely chopped carrot."),
    ("Tofu dippers", ["tofu", "cucumber", "hummus"], "Pan-fry tofu sticks until golden and serve with cucumber and hummus."),
    ("Veggie rice bowl", ["rice", "avocado", "cucumber", "corn"], "Top warm rice with sliced avocado, cucumber and corn."),
    ("Fruit salad and crackers", ["banana", "berries", "apple", "crackers"], "Chop the fruit into small pieces and pack crackers on the side."),
    ("Banana oatmeal", ["oats", "banana"], "Cook the oats with water until soft, stir in sliced banana and let it cool a little."),
    ("Berry oatmeal", ["oats", "berries"], "Cook the oats with water until soft and top with berries."),
    ("Apple oats", ["oats", "apple"], "Cook the oats with finely chopped apple until both are soft."),
    ("Cereal and milk", ["cereal", "milk"], "Pour cereal into a bowl and add cold milk."),
    ("Scrambled eggs on toast", ["egg", "bread"], "Scramble the eggs until fully set and serve on toast."),
    ("Peanut butter toast", ["bread", "peanutbutter"], "Toast the bread and spread on a thin layer of peanut butter."),
    ("Banana berry smoothie", ["milk", "banana", "berries"], "Blend everything until smooth."),
    ("Loaded baked potato", ["potato", "beans", "cheese"], "Bake or microwave the potato until soft, then fill with warm beans and cheese."),
    ("Chicken and potatoes", ["potato", "chicken", "carrot", "peas"], "Roast or boil potato pieces and carrot until soft, and serve with warm chicken and peas."),
    ("Bean tacos", ["tortilla", "beans", "tomato", "lettuce"], "Warm the beans and let your kid fill the tortilla with beans, tomato and lettuce."),
    ("Chicken pasta", ["pasta", "chicken", "peas"], "Cook the pasta, then stir in warm chicken pieces and peas."),
    ("Potato veggie mash", ["potato", "carrot", "peas"], "Boil potato and carrot until soft, mash them and stir in the peas."),
    ("Tofu veggie stir-fry", ["rice", "tofu", "carrot", "cucumber"], "Brown tofu cubes, add thin carrot and cucumber sticks and serve over rice."),
    ("Shrimp fried rice", ["rice", "shrimp", "peas", "carrot"], "Cook the shrimp until pink all the way through, cut into small pieces and stir-fry with cooked rice, peas and carrot."),
    ("Shrimp pasta", ["pasta", "shrimp", "tomato"], "Cook the pasta. Cook small shrimp until pink all the way through, add chopped tomato and toss together."),
    ("Shrimp tacos", ["tortilla", "shrimp", "lettuce", "tomato"], "Cook the shrimp until pink all the way through, remove the tails and fill the tortilla with shrimp, lettuce and tomato."),
    ("Salmon rice bowl", ["rice", "salmon", "cucumber"], "Cook the salmon until it flakes, check for bones and serve over rice with cucumber."),
    ("Salmon and potatoes", ["potato", "salmon", "peas"], "Bake the salmon until it flakes, check for bones and serve with soft potatoes and peas."),
    ("Chicken quesadilla", ["tortilla", "chicken", "cheese"], "Fill the tortilla with small chicken pieces and cheese, fold and warm in a pan until melted."),
    ("Beef tacos", ["tortilla", "beef", "lettuce", "tomato"], "Brown the beef until no pink is left, then fill the tortilla with beef, lettuce and tomato."),
    ("Ham and cheese sandwich", ["bread", "ham", "cheese"], "Layer ham and cheese between bread and cut into halves or shapes."),
    ("Bacon and egg toast", ["bread", "bacon", "egg"], "Cook the bacon until crisp and the egg until fully set, then serve on toast."),
    ("Bacon lettuce tomato wrap", ["tortilla", "bacon", "lettuce", "tomato"], "Cook the bacon until crisp and roll it up with lettuce and tomato."),
    ("Sausage and potatoes", ["potato", "sausage", "peas"], "Cook the sausage all the way through, slice it lengthwise into small pieces and serve with potatoes and peas."),
    ("Sausage pasta", ["pasta", "sausage", "tomato"], "Cook the sausage all the way through, cut into small half-moons and toss with pasta and chopped tomato."),
    ("Lamb rice bowl", ["rice", "lamb", "cucumber"], "Cook small pieces of lamb thoroughly and serve over rice with cucumber."),
    ("Fish tacos", ["tortilla", "whitefish", "lettuce"], "Cook the fish until it flakes, check for bones and fill the tortilla with fish and lettuce."),
    ("Fish with potatoes and broccoli", ["potato", "whitefish", "broccoli"], "Bake the fish until it flakes, check for bones and serve with soft potatoes and broccoli."),
    ("Crab sandwich", ["bread", "crab", "cucumber"], "Check the crab for bits of shell, then layer it on bread with cucumber."),
    ("Cream cheese cucumber sandwich", ["bread", "creamcheese", "cucumber"], "Spread cream cheese on bread and add thin cucumber slices."),
    ("Almond butter banana toast", ["bread", "almondbutter", "banana"], "Toast the bread, spread a thin layer of almond butter and top with banana."),
    ("Lentil soup", ["lentils", "carrot", "onion"], "Simmer lentils with chopped carrot and onion until very soft. Cool before serving."),
    ("Chickpea salad", ["chickpeas", "cucumber", "tomato"], "Lightly mash the chickpeas and mix with chopped cucumber and tomato."),
    ("Broccoli cheese pasta", ["pasta", "broccoli", "cheese"], "Cook pasta and broccoli until soft, then stir in cheese until melted."),
    ("Spinach omelet", ["egg", "spinach", "cheese"], "Whisk the eggs, add chopped spinach and cheese and cook until fully set."),
    ("Veggie fajitas", ["tortilla", "pepper", "onion", "beans"], "Cook thin strips of pepper and onion until soft and fill the tortilla with them and warm beans."),
    ("Mushroom quesadilla", ["tortilla", "mushroom", "cheese"], "Cook chopped mushrooms until soft, then fold into a tortilla with cheese and warm until melted."),
    ("Zucchini tomato pasta", ["pasta", "zucchini", "tomato"], "Cook chopped zucchini and tomato into a soft sauce and toss with pasta."),
    ("Sweet potato bean bowl", ["sweetpotato", "beans", "corn"], "Bake or microwave the sweet potato until soft and top with beans and corn."),
    ("Olive hummus wrap", ["tortilla", "olives", "hummus", "lettuce"], "Spread hummus, add chopped pitted olives and lettuce, and roll."),
    ("Mango yogurt", ["mango", "yogurt"], "Stir small pieces of mango into yogurt."),
    ("Orange banana fruit cup", ["orange", "banana"], "Remove any seeds, chop into small pieces and mix in a cup."),
    ("Ham and pineapple toast", ["bread", "ham", "pineapple", "cheese"], "Top bread with ham, small pineapple pieces and cheese, and toast until melted."),
    ("Watermelon and cheese plate", ["watermelon", "cheese", "crackers"], "Cut seedless watermelon into small pieces and serve with cheese and crackers."),
]

# Which times of day each dish suits.
B, L, S, D = "breakfast", "lunch", "snack", "dinner"
MEALS = {
    "Grilled cheese": [L, D], "Turkey roll-ups": [L, S], "Cheese quesadilla": [L, S, D],
    "Bean and cheese wrap": [L, D], "Chicken veggie wrap": [L, D], "Hummus veggie wrap": [L],
    "Egg salad sandwich": [L], "Tuna sandwich": [L], "Turkey sandwich": [L], "PB banana sandwich": [B, L],
    "Apple dippers": [S], "Banana yogurt pops": [S], "Yogurt parfait": [B, S], "Mac and cheese with peas": [L, D],
    "Pasta salad": [L, D], "Chicken fried rice": [L, D], "Egg fried rice": [L, D], "Rice and beans bowl": [L, D],
    "Cracker stackers": [L, S], "Hummus snack box": [L, S], "Fruit and cheese box": [L, S],
    "Egg and veggie muffins": [B, L, S], "Avocado toast": [B, L, S], "Avocado bean wrap": [L, D],
    "Tomato pasta": [L, D], "Tofu fried rice": [L, D], "Tofu dippers": [L, S, D], "Veggie rice bowl": [L, D],
    "Fruit salad and crackers": [B, S], "Banana oatmeal": [B], "Berry oatmeal": [B], "Apple oats": [B, S],
    "Cereal and milk": [B, S], "Scrambled eggs on toast": [B, D], "Peanut butter toast": [B, S],
    "Banana berry smoothie": [B, S], "Loaded baked potato": [L, D], "Chicken and potatoes": [D],
    "Bean tacos": [L, D], "Chicken pasta": [L, D], "Potato veggie mash": [D], "Tofu veggie stir-fry": [D],
    "Shrimp fried rice": [L, D], "Shrimp pasta": [L, D], "Shrimp tacos": [L, D], "Salmon rice bowl": [L, D],
    "Salmon and potatoes": [D],
    "Bacon and egg toast": [B], "Bacon lettuce tomato wrap": [L], "Sausage and potatoes": [D], "Sausage pasta": [L, D],
    "Lamb rice bowl": [L, D], "Fish tacos": [L, D], "Fish with potatoes and broccoli": [D], "Crab sandwich": [L],
    "Cream cheese cucumber sandwich": [L, S], "Almond butter banana toast": [B, S], "Lentil soup": [L, D],
    "Chickpea salad": [L, S], "Broccoli cheese pasta": [L, D], "Spinach omelet": [B, D], "Veggie fajitas": [D],
    "Mushroom quesadilla": [L, D], "Zucchini tomato pasta": [D], "Sweet potato bean bowl": [L, D],
    "Olive hummus wrap": [L], "Mango yogurt": [B, S], "Orange banana fruit cup": [B, S],
    "Ham and pineapple toast": [L, D], "Watermelon and cheese plate": [S], "Chicken quesadilla": [L, S, D], "Beef tacos": [L, D], "Ham and cheese sandwich": [L],
}

# How much work each dish is: 1 no cooking, 2 quick, 3 (everything else) takes a while.
NO_COOK = {
    "Turkey roll-ups", "Turkey sandwich", "Tuna sandwich", "PB banana sandwich", "Apple dippers", "Banana yogurt pops",
    "Yogurt parfait", "Cracker stackers", "Hummus snack box", "Fruit and cheese box", "Hummus veggie wrap",
    "Chicken veggie wrap", "Fruit salad and crackers", "Cereal and milk", "Banana berry smoothie",
    "Ham and cheese sandwich", "Crab sandwich", "Cream cheese cucumber sandwich", "Olive hummus wrap", "Mango yogurt",
    "Orange banana fruit cup", "Watermelon and cheese plate", "Avocado bean wrap", "Peanut butter toast",
    "Chickpea salad", "Almond butter banana toast",
}
QUICK = {
    "Grilled cheese", "Cheese quesadilla", "Bean and cheese wrap", "Egg salad sandwich", "Avocado toast",
    "Mac and cheese with peas", "Scrambled eggs on toast", "Banana oatmeal", "Berry oatmeal", "Apple oats",
    "Egg fried rice", "Chicken quesadilla", "Bacon and egg toast", "Bacon lettuce tomato wrap", "Spinach omelet",
    "Mushroom quesadilla", "Ham and pineapple toast", "Tofu dippers", "Veggie rice bowl",
}
assert NO_COOK | QUICK <= set(MEALS) and not NO_COOK & QUICK
def effort(name): return 1 if name in NO_COOK else 2 if name in QUICK else 3

# About how much of each food one kid needs.
AMOUNTS = {
    "bread": "2 slices", "tortilla": "1", "pasta": "1/2 cup dry", "rice": "1 cup cooked", "crackers": "6",
    "oats": "1/2 cup", "cereal": "1 cup", "cheese": "1 slice or 1/4 cup", "yogurt": "1/2 cup", "milk": "3/4 cup",
    "egg": "1 or 2", "chicken": "1/2 cup", "turkey": "2 or 3 slices", "tuna": "1/2 small can", "salmon": "1 small piece",
    "shrimp": "4 or 5", "beef": "1/3 cup", "ham": "2 slices", "bacon": "2 strips", "sausage": "1", "lamb": "1/3 cup",
    "whitefish": "1 small piece", "crab": "1/3 cup", "beans": "1/2 cup", "tofu": "1/2 cup cubes",
    "hummus": "3 tablespoons", "peanutbutter": "1 to 2 tablespoons", "almondbutter": "1 to 2 tablespoons",
    "creamcheese": "2 tablespoons", "lentils": "1/3 cup dry", "chickpeas": "1/2 cup", "cucumber": "1/4",
    "carrot": "1 small", "tomato": "1 small", "lettuce": "2 leaves", "corn": "1/3 cup", "peas": "1/3 cup",
    "avocado": "1/2", "potato": "1 medium", "broccoli": "1/2 cup", "spinach": "a handful", "onion": "1/4",
    "pepper": "1/2", "mushroom": "3", "zucchini": "1/2", "sweetpotato": "1 small", "olives": "5, pitted",
    "apple": "1 small", "banana": "1", "berries": "1/2 cup", "grapes": "1/2 cup", "orange": "1 small",
    "mango": "1/2 cup", "pineapple": "1/3 cup", "watermelon": "1 cup",
}
assert set(AMOUNTS) == set(FOODS)

root = pathlib.Path(__file__).resolve().parent.parent
ios = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path.home() / "Downloads" / "LunchBuddy (iOS version)"

def q(s): return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'
assert {f for _, needs, _ in RECIPES for f in needs} == set(FOODS), "unused food"
assert set(MEALS) == {n for n, _, _ in RECIPES}
# The full instructions replace the one-line summaries above.
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
sys.dont_write_bytecode = True
from steps import STEPS
assert set(STEPS) == set(MEALS), set(STEPS) ^ set(MEALS)
RECIPES = [(n, f, STEPS[n]) for n, f, _ in RECIPES]

# Cuisines add their own foods and dishes on top of the ordinary ones.
import cuisines
assert not set(cuisines.FOODS) & set(FOODS)
FOOD_CUISINES = {i: v[6] for i, v in cuisines.FOODS.items()}
for i, (n, g, a, k, e, amount, _) in cuisines.FOODS.items():
    FOODS[i] = (n, g, a, k, e)
    AMOUNTS[i] = amount
GROUPS.append("Sauces & spices")
FOODS = dict(sorted(FOODS.items(), key=lambda item: GROUPS.index(item[1][1])))
DISH_CUISINES = {}
for c, names in cuisines.TAGS.items():
    for n in names:
        assert n in MEALS, n
        DISH_CUISINES.setdefault(n, []).append(c)
EFFORTS = {n: effort(n) for n, _, _ in RECIPES}
for n, needs, meals, work, c, how in cuisines.DISHES:
    assert n not in MEALS and all(f in FOODS for f in needs), n
    RECIPES.append((n, needs, how))
    MEALS[n] = meals
    EFFORTS[n] = work
    DISH_CUISINES[n] = [c]
assert {f for _, needs, _ in RECIPES for f in needs} == set(FOODS), "unused food"

for _, needs, _ in RECIPES:
    assert all(n in FOODS for n in needs), needs

head = "// Generated by tools/recipes.py in the Android project. Do not edit by hand.\n"
kt = head + "package com.obliprabu.lunchbuddy\n\nobject LunchData {\n    val foods = listOf(\n"
kt += "".join(f"        Food({q(i)}, {q(n)}, {q(g)}, setOf<String>({', '.join(map(q, a))}), {q(k)}, {q(e)}, {q(AMOUNTS[i])}, setOf<String>({', '.join(map(q, FOOD_CUISINES.get(i, [])))})),\n" for i, (n, g, a, k, e) in FOODS.items())
kt += "    )\n\n    val dishes = listOf(\n"
kt += "".join(f"        Dish({q(n)}, listOf({', '.join(map(q, f))}), setOf({', '.join(map(q, MEALS[n]))}), {q(h)}, {EFFORTS[n]}, setOf<String>({', '.join(map(q, DISH_CUISINES.get(n, [])))})),\n" for n, f, h in RECIPES)
kt += "    )\n}\n"
(root / "app/src/main/java/com/obliprabu/lunchbuddy/LunchData.kt").write_text(kt)

sw = head + "enum LunchData {\n    static let foods: [Food] = [\n"
sw += "".join(f"        Food(id: {q(i)}, name: {q(n)}, group: {q(g)}, allergens: [{', '.join(map(q, a))}], kind: {q(k)}, emoji: {q(e)}, amount: {q(AMOUNTS[i])}, cuisines: [{', '.join(map(q, FOOD_CUISINES.get(i, [])))}]),\n" for i, (n, g, a, k, e) in FOODS.items())
sw += "    ]\n\n    static let dishes: [Dish] = [\n"
sw += "".join(f"        Dish(name: {q(n)}, needs: [{', '.join(map(q, f))}], meals: [{', '.join(map(q, MEALS[n]))}], how: {q(h)}, effort: {EFFORTS[n]}, cuisines: [{', '.join(map(q, DISH_CUISINES.get(n, [])))}]),\n" for n, f, h in RECIPES)
sw += "    ]\n}\n"
(ios / "LunchBuddy/LunchData.swift").write_text(sw)
print(len(FOODS), "foods,", len(RECIPES), "dishes")
