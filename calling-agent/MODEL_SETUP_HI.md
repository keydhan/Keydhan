# KeyDhan Calling Agent — Offline AI Model

## चुना गया मॉडल

- Model: Qwen3-0.6B, LiteRT-LM INT4
- File: `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`
- Approx. download size: 328 MiB
- Context: 4,096 tokens
- License: Apache-2.0
- Official model repository: https://huggingface.co/litert-community/Qwen3-0.6B
- Direct file: https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm

यह pre-converted official model है। इसे खाली source file बनाकर या rename करके तैयार नहीं किया जा सकता। Model weights और tokenizer वाला असली binary Hugging Face से डाउनलोड करना होगा। इसे GitHub repository या APK में commit नहीं किया गया है क्योंकि यह बड़ा binary है; APK हल्का रहेगा और user इसे अलग से import करेगा।

## Redmi 17 5G के लिए सावधानी

डिवाइस में 6 GB physical RAM है। INT4 0.6B model को छोटे मॉडल के रूप में चुना गया है, लेकिन वास्तविक RAM usage, speed और heat को Redmi 17 5G पर test करना जरूरी है। पहले CPU backend से test करें। GPU optimized इस नई file के लिए LiteRT-LM Android 0.19.0 या नया runtime जरूरी है।

## Setup

1. फोन में पर्याप्त खाली storage और Wi-Fi रखें।
2. ऊपर दिया direct file link खोलकर `.litertlm` file डाउनलोड करें।
3. KeyDhan Calling Agent में Model Manager → Import Model → Downloads से file चुनें।
4. Import पूरा होने पर Offline AI test में Hindi और English के 5 प्रश्न चलाएँ।
5. फोन गर्म हो या memory warning आए तो model बंद करके app restart करें।

## Privacy

Model inference on-device रहेगा। Customer name, phone, loan details या call notes को model provider पर भेजने की जरूरत नहीं है। Online AI feature अलग और optional है।

## Important implementation note

A `.litertlm` file is not a plain text asset. The app must pass the imported file's absolute path to LiteRT-LM Engine, initialize Engine off the UI thread, create a Conversation, and stream responses. The actual on-device runtime and Redmi hardware test must pass before marking Offline AI as complete.
