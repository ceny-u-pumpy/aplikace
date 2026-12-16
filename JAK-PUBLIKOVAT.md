# Jak balíček publikovat na GitHubu

Tento soubor je jen pro autora, do repozitáře ho dávat nemusíte.

1. Na github.com vytvořte účet na e-mail aplikace.marek@gmail.com
   (pokud ho ještě nemáte) a zapněte dvoufázové ověření.
2. Vytvořte nové veřejné repozitáře, třeba `ceny-u-pumpy`.
   Nezaškrtávejte vytvoření README ani licence – balíček je obsahuje.
3. Rozbalte `ceny-u-pumpy-github.zip` a nahrajte obsah složky
   `github-ceny-u-pumpy` do repozitáře (Upload files, nebo git).
   **Nikdy nenahrávejte podpisový klíč** (`debug.keystore`),
   soubor `local.properties` ani žádné tokeny a API klíče.
   Balíček je neobsahuje a `.gitignore` je chrání.
4. V záložce **Releases** vytvořte vydání `v0.10.34`, text
   zkopírujte ze souboru `RELEASE-v0.10.34.md` a jako přílohu
   přidejte `Ceny-u-pumpy-v0.10.34.apk`.
5. Odkaz na Releases pošlete testerům spolu s návodem
   `TESTOVANI.md` (je i přímo v repozitáři).
6. Před veřejným vydáním rozhodněte o licenci v souboru `LICENSE`
   (zatím je tam návrh MIT) a smažte z něj poznámku o návrhu.
