# First aid: thirteen cases

He is a nursing intern and works first aid at a mall, so this is reference
material that gets used for real. The rules this was written under:

- **Egypt first.** The emergency number in the app is **123** (ambulance); fire
  180, police 122. Generic advice that says 999 or 112 is wrong here.
- **Every case names its source**, and the source is shown at the bottom of the
  case on the phone, not only in this file.
- **"Do not" is its own list**, because most first-aid harm is something done
  with good intentions: ice on a burn, a spoon in a seizure, vomiting induced
  after poison, a tourniquet left on.
- **No invented steps.** Where Egyptian practice or supply differs (ORS from a
  pharmacy, antivenom only in hospital), the case says so.

## The thirteen

| # | Case | Call 123 when | Source |
| --- | --- | --- | --- |
| 1 | الاختناق | cannot breathe, speak or cough | Red Cross Guidelines Database, Management of Foreign Body Airway Obstruction (ILCOR 2020, updated 2023) |
| 2 | نزيف شديد | bleeding will not stop with pressure, spurting, unconscious | IFRC International First Aid Guidelines 2020, bleeding / amputation |
| 3 | الحروق | large, face/hands/joints, electrical, chemical, child, blistering | IFRC 2020, burns and chemical burns; NHS first aid |
| 4 | الإغماء | not awake within a minute, abnormal breathing, head injury, chest pain | IFRC 2020, feeling faint; NHS first aid |
| 5 | التشنجات | longer than 5 minutes, repeated, first ever, in water | IFRC 2020, seizure; NHS first aid |
| 6 | الكسور | open fracture, deformity, cannot move, numbness, thigh/hip/neck | IFRC 2020, fractures, sprains and strains |
| 7 | لدغة العقرب | child, severe pain, numbness, spasms, breathing trouble, face/neck | IFRC 2020, insect bites or stings; WHO scorpion envenoming |
| 8 | التسمم | any medicine or chemical, unconscious, fitting, breathing trouble | IFRC 2020, poisoning; NHS first aid |
| 9 | ضربة الشمس | high temperature with changed consciousness, hot dry skin, collapse | IFRC 2020, hyperthermia; WHO heat and health |
| 10 | الجفاف | cannot drink, no urine, drowsy, ongoing diarrhoea and vomiting | IFRC 2020, dehydration; WHO oral rehydration |
| 11 | طفل سخونته عالية | under 3 months at 38C, fit, breathing trouble, non-blanching rash, floppy | IFRC 2020, fever; NHS fever in children |
| 12 | الحساسية المفرطة | any breathing trouble, throat or face swelling, wheeze, collapse | IFRC 2020, allergic reaction and anaphylaxis |
| 13 | الإنعاش القلبي الرئوي | unresponsive and not breathing normally | NHS / St John Ambulance "How to do CPR" (clinically reviewed 18/09/2026); IFRC 2020, CPR |

## The numbers that matter

- **Choking**: up to **5 back blows**, then up to **5 abdominal or chest
  thrusts**, repeating in cycles; a finger sweep only if an object is *seen*.
- **CPR**: check breathing for up to **10 seconds**, compressions **5-6 cm**
  deep at **100-120 per minute**, **30:2**, swap rescuer every 2 minutes.
- **Burns**: cool with running water for **20 minutes**, never ice.
- **Seizure**: time it, protect the head, nothing in the mouth, call at **5
  minutes**.
- **Anaphylaxis**: adrenaline into the **outer thigh** first, then 123; an
  antihistamine is not a substitute.
- **Heat stroke**: cool immediately (cold packs at neck, armpits, groin) and
  call 123; it is an emergency, not heat exhaustion.

## How it behaves in the app

- HUD row **"الإسعافات الأولية"** opens the list; each case opens to its
  emergency line, the steps, the "do not"s and its source.
- By voice: "إسعافات أولية اختناق", "اعمل إيه في الحرق", "عقرب لدغني" -> it
  speaks the emergency line and the first three steps, and opens the case on
  screen. This path never touches the network or the model, so it works with no
  signal, which is when it is needed.
- The emergency number is on the screen before the steps, always.

## Limits

- This is a reference, not training, and not a substitute for calling 123.
- Drug doses are deliberately not given: "paracetamol by weight, ask the
  pharmacist" is in the child-fever case, because a wrong dose in an app is
  worse than no dose.
- The sources above are the ones the wording follows; any change to a step
  should be checked against the named source before it ships.
