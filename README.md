# Mapeador

Mapeador de teclado e mouse para toques no Android (serviço de acessibilidade, sem root).

## Gerar o APK pelo celular (GitHub, sem PC)
1. Crie um repositório no GitHub e envie todos os arquivos desta pasta (inclusive `.github`).
2. Aba **Actions** > **Build APK** > **Run workflow**.
3. Quando terminar, baixe o artefato **mapeador-apk** e instale o `app-debug.apk`.

## Gerar pelo Android Studio (PC)
Abra a pasta, espere o sync e use Build > Build APK(s).

## Usar
1. Instale o APK. No Android 13+, em Informações do app > menu ⋮ > **Permitir configurações restritas**.
2. Ative o serviço **Mapeador** em Acessibilidade.
3. Toque na bolinha vermelha: **Editar** monta o layout, **Jogar** liga o mapeamento.
4. Jogando, **F1** solta/prende o mouse.
