#!/usr/bin/env python3
"""Fetch one Wikimedia Commons image per catalogue product and attach via admin API.

Usage (dev backend on :8082):
  1. PUT a staff token in /tmp/f2c-dev-token.txt  (or edit TOKEN below)
  2. python3 scripts/fetch-product-images.py

Resumable: progress is checkpointed to /tmp/f2c-image-state.json.
Images are public-domain/CC-licensed Commons files matched by product name —
review mismatches before production use.
"""
import csv, json, os, re, ssl, time, urllib.error, urllib.request, urllib.parse

BASE = os.environ.get('F2C_API', 'http://localhost:8082/api/v1')
ROOT = os.environ.get('F2C_DATASET', 'original-product-catalogue')
TOKEN = os.environ.get('F2C_TOKEN') or open('/tmp/f2c-dev-token.txt').read().strip()
STATE = '/tmp/f2c-image-state.json'
CERTS = '/Library/Frameworks/Python.framework/Versions/3.14/lib/python3.14/site-packages/certifi/cacert.pem'
SSL_CTX = ssl.create_default_context(cafile=CERTS if os.path.exists(CERTS) else None)

def api(path, method='GET', data=None, headers=None):
    req = urllib.request.Request(BASE + path, data=data, method=method,
        headers={'Authorization': f'Bearer {TOKEN}', **(headers or {})})
    return json.load(urllib.request.urlopen(req, timeout=30))

def get_json(url, retries=2):
    for attempt in range(retries + 1):
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'F2C-catalogue-loader/1.0 (dev@farmers2customers.local)'})
            return urllib.request.urlopen(req, timeout=30, context=SSL_CTX)
        except urllib.error.HTTPError as e:
            if e.code == 429 and attempt < retries:
                wait = int(e.headers.get('Retry-After') or 3)
                time.sleep(max(wait, 3))
                continue
            raise

products = []
page = 0
while True:
    d = api(f'/admin/products?size=100&page={page}')
    content = d.get('content', d if isinstance(d, list) else [])
    products.extend(content)
    if len(content) < 100:
        break
    page += 1
print('products indexed:', len(products), flush=True)

state = json.load(open(STATE)) if os.path.exists(STATE) else {}
for p in products:
    if p.get('imageUrl') or p.get('primaryImageUrl') or p.get('images'):
        state[p.get('sku') or str(p.get('id'))] = 'ok'

# Indian-market produce names -> terms Wikimedia Commons actually indexes.
# Each entry maps a lowercased catalogue name to ordered fallback queries;
# the catalogue name itself is always tried first.
ALIASES = {
    'amla': ['indian gooseberry', 'phyllanthus emblica', 'amla fruit'],
    'amaranthus leaves': ['amaranth greens', 'red amaranth', 'amaranthus tricolor'],
    'amaranthus leaves / dantu': ['amaranth greens', 'red amaranth', 'amaranthus tricolor'],
    'banana stem': ['banana pseudostem', 'vazhaithandu', 'banana stem food'],
    'bay leaf': ['laurus nobilis', 'bay laurel', 'tej patta'],
    'drumstick': ['moringa oleifera', 'drumstick tree', 'moringa'],
    'drumstick leaves': ['moringa leaves', 'moringa oleifera leaves'],
    'moringa pods': ['moringa pods', 'drumstick', 'moringa oleifera'],
    'bottle gourd': ['bottle gourd', 'lagenaria siceraria', 'calabash'],
    'bitter gourd': ['bitter gourd', 'bitter melon', 'momordica charantia'],
    'ridge gourd': ['ridge gourd', 'luffa acutangula', 'tori'],
    'snake gourd': ['snake gourd', 'padwal', 'trichosanthes'],
    'ash gourd': ['ash gourd', 'winter melon', 'benincasa hispida'],
    'ivy gourd': ['ivy gourd', 'coccinia grandis', 'tindora'],
    'tindora': ['tindora', 'ivy gourd', 'ivy gourd coccinia'],
    'pointed gourd': ['pointed gourd', 'parwal', 'trichosanthes dioica'],
    'parwal': ['parwal', 'pointed gourd'],
    'kantola': ['kantola', 'teasel gourd', 'cardiospermum'],
    'teasel gourd': ['teasel gourd', 'cardiospermum halicacabum', 'bubble pod'],
    'chayote': ['chayote', 'chow chow', 'sechium edule'],
    'colocasia': ['colocasia', 'taro', 'colocasia esculenta'],
    'taro leaves': ['taro leaves', 'colocasia leaves'],
    'colocasia stem': ['taro stem', 'colocasia stem'],
    'elephant foot yam': ['elephant foot yam', 'amorphophallus paeoniifolius', 'jinjira'],
    'raw banana': ['plantain', 'raw banana', 'green banana'],
    'plantain': ['plantain', 'cooking banana', 'musa'],
    'red banana': ['red banana', 'banana', 'musa'],
    'yelakki banana': ['banana', 'musa'],
    'nendran banana': ['banana', 'plantain', 'musa'],
    'robusta banana': ['banana', 'musa'],
    'poovan banana': ['banana', 'musa'],
    'rasthali banana': ['banana', 'musa'],
    'raw papaya': ['papaya', 'carica papaya'],
    'green papaya': ['papaya', 'green papaya'],
    'red papaya': ['papaya', 'red papaya'],
    'solo papaya': ['papaya', 'red papaya'],
    'taiwan papaya': ['papaya'],
    'raw jackfruit': ['jackfruit', 'artocarpus heterophyllus'],
    'green jackfruit bulbs': ['jackfruit', 'jackfruit bulbs'],
    'red jackfruit': ['jackfruit', 'red jackfruit'],
    'yellow jackfruit': ['jackfruit'],
    'seedless jackfruit': ['jackfruit'],
    'banana flower': ['banana flower', 'banana blossom'],
    'banana flower fruit': ['banana', 'banana fruit'],
    'banana stem': ['banana stem', 'banana pith'],
    'amaranth leaves': ['amaranthus', 'amaranth leaves', 'callaloo'],
    'amaranth stem': ['amaranthus stem'],
    'red amaranth': ['amaranthus', 'red amaranth'],
    'green amaranth': ['amaranthus', 'green amaranth'],
    'coriander leaves': ['coriander leaves', 'cilantro', 'coriandrum sativum'],
    'curry leaves': ['curry leaves', 'murraya koenigii'],
    'curry leaf sprigs': ['curry leaves', 'murraya koenigii'],
    'mint leaves': ['mint leaves', 'spearmint', 'mentha'],
    'fenugreek leaves': ['fenugreek leaves', 'methi', 'trigonella foenum-graecum'],
    'fenugreek sprouts': ['fenugreek sprouts', 'methi'],
    'malabar spinach': ['malabar spinach', 'basella alba', 'poi'],
    'sorrel leaves': ['sorrel', 'ambadi', 'oxalis'],
    'purslane': ['purslane', 'portulaca oleracea'],
    'dill leaves': ['dill', 'anethum graveolens'],
    'agathi leaves': ['sesbania', 'agathi', 'sesbania grandiflora'],
    'gongura leaves': ['gongura', 'hibiscus sabdariffa', 'roselle'],
    'water spinach': ['water spinach', 'ipomoea aquatica', 'kangkong'],
    'mustard greens': ['mustard greens', 'brassica juncea', 'sarson'],
    'mustard sprouts': ['mustard sprouts'],
    'pak choi': ['pak choi', 'bok choy', 'brassica rapa'],
    'chinese cabbage': ['napa cabbage', 'chinese cabbage', 'brassica rapa pekinensis'],
    'hyacinth beans': ['hyacinth beans', 'sem', 'lablab purpureus'],
    'cluster beans': ['cluster beans', 'gavarfali', 'cyamopsis tetragonoloba'],
    'french beans': ['green beans', 'french beans', 'phaseolus vulgaris'],
    'french beans fine': ['green beans', 'french beans'],
    'broad beans': ['broad beans', 'fava beans', 'vicia faba'],
    'field beans': ['field beans', 'cowpea', 'vigna unguiculata'],
    'green chickpeas': ['green chickpeas', 'chana', 'cicer arietinum'],
    'snow peas': ['snow peas', 'pisum sativum'],
    'sugar snap peas': ['sugar snap peas', 'snap pea'],
    'edamame': ['edamame', 'soybean'],
    'long beans': ['long beans', 'yardlong beans', 'vigna unguiculata'],
    'yardlong beans': ['yardlong beans', 'long beans'],
    'winged beans': ['winged beans', 'psophocarpus tetragonolobus'],
    'red okra': ['okra', 'red okra', 'abelmoschus esculentus'],
    'tender okra': ['okra', 'tender okra'],
    'baby corn': ['baby corn', 'corn'],
    'baby corn fresh': ['baby corn', 'corn'],
    'sweet corn': ['sweet corn', 'corn', 'zea mays'],
    'corn - desi maize': ['corn', 'maize', 'zea mays'],
    'purple cauliflower': ['cauliflower', 'purple cauliflower'],
    'romanesco': ['romanesco', 'romanesco broccoli'],
    'brussels sprouts vegetable': ['brussels sprouts'],
    'rocket leaves': ['rocket', 'arugula', 'eruca sativa'],
    'endive': ['endive', 'chicory'],
    'watercress': ['watercress', 'nasturtium officinale'],
    'basil leaves': ['basil', 'ocimum basilicum'],
    'thai basil': ['thai basil', 'ocimum basilicum'],
    'kaffir lime leaves': ['kaffir lime', 'citrus hystrix', 'makrut lime'],
    'galangal': ['galangal', 'alpinia galanga', 'lesser galangal'],
    'lotus root': ['lotus root', 'nelumbo nucifera'],
    'lotus stem': ['lotus stem', 'lotus root'],
    'bamboo shoot': ['bamboo shoot', 'bamboo'],
    'fiddlehead fern': ['fiddlehead fern', 'matteuccia struthiopteris'],
    'fresh coconut': ['coconut', 'cocos nucifera'],
    'tender coconut': ['coconut', 'tender coconut', 'green coconut'],
    'coconut': ['coconut', 'cocos nucifera'],
    'chayote shoots': ['chayote', 'chow chow'],
    'baby spinach': ['spinach', 'baby spinach'],
    'green garlic': ['garlic', 'allium sativum'],
    'green garlic chives': ['garlic chives', 'allium tuberosum'],
    'chives': ['chives', 'allium schoenoprasum'],
    'sweet lime': ['sweet lime', 'mosambi', 'citrus limetta'],
    'mosambi': ['sweet lime', 'mosambi', 'citrus limetta'],
    'kinnow': ['kinnow', 'citrus nobilis'],
    'amla': ['amla', 'emblica officinalis', 'indian gooseberry'],
    'amla large': ['amla', 'emblica officinalis'],
    'amla small': ['amla', 'emblica officinalis'],
    'indian gooseberry': ['amla', 'emblica officinalis', 'indian gooseberry'],
    'jamun': ['jamun', 'syzygium cumini', 'java plum'],
    'black jamun': ['jamun', 'syzygium cumini'],
    'white jamun': ['jamun', 'syzygium cumini'],
    'wood apple': ['wood apple', 'limonia acidissima'],
    'bael': ['aegle marmelos', 'bael', 'bel'],
    'tamarind': ['tamarind', 'tamarindus indica'],
    'fresh tamarind': ['tamarind', 'tamarindus indica'],
    'tamarillo': ['tamarillo', 'solanum betaceum'],
    'fresh kokum': ['kokum', 'garcinia indica'],
    'kokum fruit': ['kokum', 'garcinia indica'],
    'karonda': ['karonda', 'carissa carandas'],
    'phalsa': ['phalsa', 'grewia asiatica'],
    'ber': ['ber', 'ziziphus mauritiana', 'indian jujube'],
    'indian jujube': ['ber', 'ziziphus mauritiana', 'indian jujube'],
    'palmyra fruit': ['palmyra fruit', 'borassus flabellifer'],
    'ice apple': ['ice apple', 'palmyra', 'nungu'],
    'sapota': ['sapota', 'achras zapota', 'chikoo'],
    'chikoo': ['chikoo', 'sapota', 'achras zapota'],
    'custard apple': ['custard apple', 'annona squamosa', 'sitaphal'],
    'sitaphal balanagar': ['custard apple', 'annona squamosa'],
    'sugar apple': ['sugar apple', 'annona squamosa'],
    'atemoya': ['atemoya', 'annona'],
    'soursop': ['soursop', 'graviola', 'annona muricata'],
    'ramphal': ['ramphal', 'rose apple', 'syzygium jambos'],
    'rose apple': ['rose apple', 'syzygium jambos', 'chambakka'],
    'water apple': ['water apple', 'syzygium aqueum'],
    'wax apple': ['wax apple', 'syzygium samarangense'],
    'java apple': ['java apple', 'syzygium samarangense'],
    'lakshman phal': ['lakshman phal', 'elephant apple', 'dillenia indica'],
    'mulberry': ['mulberry', 'morus'],
    'litchi': ['litchi', 'lychee', 'litchi chinensis'],
    'longan': ['longan', 'dimocarpus longan'],
    'thai longan': ['longan', 'dimocarpus longan'],
    'rambutan': ['rambutan', 'nephelium'],
    'red rambutan': ['rambutan', 'nephelium'],
    'yellow rambutan': ['rambutan'],
    'mangosteen': ['mangosteen', 'garcinia mangostana'],
    'mangosteen purple': ['mangosteen'],
    'passion fruit': ['passion fruit', 'passiflora'],
    'passion fruit purple': ['passion fruit'],
    'passion fruit yellow': ['passion fruit'],
    'persimmon': ['persimmon', 'diospyros kaki'],
    'star fruit': ['star fruit', 'carambola', 'averrhoa'],
    'green star fruit': ['star fruit', 'carambola'],
    'yellow star fruit': ['star fruit', 'carambola'],
    'prickly pear': ['prickly pear', 'opuntia'],
    'nashpati': ['pear', 'nashpati', 'pyrus'],
    'kashmir pear': ['pear', 'pyrus'],
    'green pear': ['pear', 'pyrus'],
    'asian pear': ['asian pear', 'pyrus'],
    'guava': ['guava', 'psidium guajava'],
    'red guava': ['guava', 'red guava'],
    'white guava': ['guava', 'white guava'],
    'allahabad guava': ['guava'],
    'thai guava': ['guava'],
    'pomelo': ['pomelo', 'citrus maxima'],
    'thai pomelo': ['pomelo', 'citrus maxima'],
    'mosambi red': ['sweet lime', 'mosambi'],
    'sweet lime red': ['sweet lime', 'mosambi'],
    'blood orange': ['blood orange', 'citrus'],
    'nagpur orange': ['orange', 'citrus sinensis'],
    'coorg orange': ['orange', 'citrus sinensis'],
    'malta orange': ['orange', 'citrus'],
    'pink grapefruit': ['grapefruit', 'citrus'],
    'yellow watermelon': ['watermelon', 'citron watermelon'],
    'seedless watermelon': ['watermelon'],
    'mini watermelon': ['watermelon'],
    'kharbuja': ['muskmelon', 'cantaloupe', 'cucumis melo'],
    'honeydew melon': ['honeydew', 'melon', 'cucumis melo'],
    'cantaloupe': ['cantaloupe', 'muskmelon', 'cucumis melo'],
    'kiran watermelon': ['watermelon'],
    'sugar baby watermelon': ['watermelon'],
    'muskmelon': ['muskmelon', 'cantaloupe', 'cucumis melo'],
    'green gram sprouts': ['moong sprouts', 'green gram sprouts', 'vigna radiata'],
    'moong sprouts': ['moong sprouts', 'mung bean sprouts'],
    'bengal gram sprouts': ['chana sprouts', 'bengal gram sprouts'],
    'black chickpea sprouts': ['chickpea sprouts'],
    'white chickpea sprouts': ['chickpea sprouts'],
    'horse gram sprouts': ['horse gram', 'macrotyloma uniflorum'],
    'moth bean sprouts': ['moth bean', 'vigna aconitifolia'],
    'cowpea sprouts': ['cowpea sprouts', 'vigna unguiculata'],
    'alfalfa sprouts': ['alfalfa sprouts', 'lucerne sprouts'],
    'radish sprouts': ['radish sprouts'],
    'broccoli sprouts': ['broccoli sprouts'],
    'lentil sprouts': ['lentil sprouts', 'masoor sprouts'],
    'red lentil sprouts': ['lentil sprouts'],
    'green pea sprouts': ['pea sprouts'],
    'pea shoots': ['pea shoots', 'pisum sativum'],
    'sunflower sprouts': ['sunflower sprouts'],
    'wheatgrass': ['wheatgrass', 'triticum'],
    'mixed sprouts': ['sprouts'],
    'jasmine': ['jasmine', 'jasminum'],
    'mysore jasmine': ['jasmine', 'jasminum'],
    'madurai jasmine': ['jasmine', 'jasminum'],
    'kakada jasmine': ['jasmine', 'jasminum'],
    'rose red': ['rose', 'rosa'],
    'rose pink': ['rose', 'rosa'],
    'rose white': ['rose', 'rosa'],
    'rose yellow': ['rose', 'rosa'],
    'desi rose': ['rose', 'rosa'],
    'paneer rose': ['rose', 'rosa'],
    'button rose': ['rose', 'rosa'],
    'marigold orange': ['marigold', 'tagetes'],
    'marigold yellow': ['marigold', 'tagetes'],
    'chrysanthemum white': ['chrysanthemum', 'chrysanthemum morifolium'],
    'chrysanthemum yellow': ['chrysanthemum'],
    'chrysanthemum purple': ['chrysanthemum'],
    'yellow chrysanthemum garland': ['chrysanthemum garland', 'marigold garland'],
    'tuberose': ['tuberose', 'polianthes tuberosa'],
    'crossandra': ['crossandra', 'firecracker flower'],
    'lotus pink': ['lotus', 'nelumbo nucifera'],
    'lotus white': ['lotus', 'nelumbo nucifera'],
    'hibiscus red': ['hibiscus', 'hibiscus rosa-sinensis'],
    'hibiscus white': ['hibiscus'],
    'hibiscus yellow': ['hibiscus'],
    'kanakambara orange': ['hibiscus', 'kanakambara'],
    'dahlia': ['dahlia'],
    'gerbera red': ['gerbera', 'gerbera jamesonii'],
    'gerbera yellow': ['gerbera'],
    'gerbera pink': ['gerbera'],
    'carnation': ['carnation', 'dianthus caryophyllus'],
    'orchid purple': ['orchid', 'orchidaceae'],
    'orchid white': ['orchid'],
    'blue orchid': ['orchid'],
    'lily white': ['lily', 'lilium'],
    'lily pink': ['lily', 'lilium'],
    'sunflower': ['sunflower', 'helianthus annuus'],
    'aster': ['aster', 'callistephus'],
    'zinnia': ['zinnia'],
    'petunia': ['petunia'],
    'pansy': ['pansy', 'viola'],
    'gladiolus': ['gladiolus', 'gladiolus hybridus'],
    "baby's breath": ['baby\'s breath', 'gypsophila'],
    'tulip red': ['tulip', 'tulipa'],
    'tulip yellow': ['tulip'],
    'bird of paradise': ['bird of paradise', 'strelitzia'],
    'anthurium red': ['anthurium'],
    'anthurium pink': ['anthurium'],
    'lavender': ['lavender', 'lavandula'],
    'chamomile': ['chamomile', 'matricaria'],
    'daisy': ['daisy', 'bellis perennis'],
    'ixora': ['ixora', 'ixora coccinea'],
    'parijata': ['parijata', 'Nyctanthes arbor-tristis', 'coral jasmine'],
    'champak': ['champak', 'magnolia champaca', 'champa'],
    'golden champa': ['champa', 'magnolia champaca'],
    'plumeria white': ['plumeria', 'frangipani'],
    'plumeria pink': ['plumeria', 'frangipani'],
    'night queen': ['night queen', 'cereus'],
    'orange marigold garland': ['marigold garland', 'tagetes garland'],
    'white jasmine garland': ['jasmine garland', 'jasminum garland'],
    'mixed flower bunch': ['flower bouquet', 'cut flowers'],
}

# Extra aliases for everyday produce where Commons uses a different term.
ALIASES.update({
    'brinjal': ['brinjal', 'eggplant', 'aubergine', 'solanum melongena'],
    'ladies finger': ['ladies finger', 'okra', 'bhindi', 'abelmoschus esculentus'],
    'okra': ['okra', 'ladies finger', 'abelmoschus esculentus'],
    'tinda': ['tinda', 'round gourd', 'praan'],
    'kundru': ['kundru', 'ivy gourd', 'coccinia'],
    'padwal': ['padwal', 'snake gourd', 'trichosanthes'],
    'lauki': ['lauki', 'bottle gourd', 'dudhi'],
    'dudhi': ['dudhi', 'bottle gourd', 'lauki'],
    'turai': ['turai', 'ridge gourd', 'tori'],
    'tori': ['tori', 'ridge gourd', 'luffa'],
    'petha': ['petha', 'ash gourd', 'winter melon'],
    'chichinda': ['chichinda', 'snake gourd', 'padwal'],
    'jhingi': ['jhingi', 'ivy gourd', 'tindora'],
    'potol': ['potol', 'pointed gourd', 'parwal'],
    'kolmi': ['kolmi', 'water spinach', 'ipomoea aquatica'],
    'kochur loti': ['kochur loti', 'colocasia', 'taro'],
    'sheem': ['sheem', 'broad beans', 'fava beans'],
    'al': ['al', 'amaranth', 'callaloo'],
    'pui': ['pui', 'malabar spinach', 'basella'],
    'palak': ['palak', 'spinach', 'spinacia oleracea'],
    'methi': ['methi', 'fenugreek', 'trigonella'],
    'huruli': ['huruli', 'horse gram', 'macrotyloma'],
    'alasande': ['alasande', 'field beans', 'cowpea'],
    'chavalikayi': ['chavalikayi', 'cluster beans', 'gavarfali'],
    'moog': ['moog', 'double beans', 'avarekalu'],
    'gogen': ['gogen', 'field beans', 'cowpea'],
    'bendekayi': ['bendekayi', 'ivy gourd', 'tindora'],
    'bonda': ['bonda', 'ivy gourd', 'tindora'],
    'capsicum': ['capsicum', 'bell pepper', 'capsicum annuum'],
    'capsicum green': ['green capsicum', 'green bell pepper', 'capsicum'],
    'capsicum red': ['red capsicum', 'red bell pepper', 'capsicum'],
    'capsicum yellow': ['yellow capsicum', 'yellow bell pepper', 'capsicum'],
    'capsicum orange': ['orange capsicum', 'orange bell pepper', 'capsicum'],
    'green bell pepper': ['green bell pepper', 'capsicum', 'pepper'],
    'red bell pepper': ['red bell pepper', 'capsicum', 'pepper'],
    'yellow bell pepper': ['yellow bell pepper', 'capsicum', 'pepper'],
    'orange bell pepper': ['orange bell pepper', 'capsicum', 'pepper'],
    'green capsicum': ['green capsicum', 'green bell pepper', 'capsicum'],
    'red capsicum': ['red capsicum', 'red bell pepper', 'capsicum'],
    'yellow capsicum': ['yellow capsicum', 'yellow bell pepper', 'capsicum'],
    'mushroom button': ['button mushroom', 'agaricus bisporus'],
    'mushroom oyster': ['oyster mushroom', 'pleurotus'],
    'shiitake': ['shiitake', 'lentinula edodes'],
    'portobello': ['portobello', 'agaricus bisporus'],
    'milky mushroom': ['milky mushroom', 'calocybe'],
    'mushroom': ['mushroom', 'fungi'],
    'lettuce': ['lettuce', 'lactuca sativa'],
    'iceberg lettuce': ['iceberg lettuce', 'crisphead lettuce'],
    'red lettuce': ['red lettuce', 'lettuce'],
    'butterhead lettuce': ['butterhead lettuce', 'lettuce'],
    'romaine lettuce': ['romaine lettuce', 'cos lettuce'],
    'spring onion': ['spring onion', 'scallion', 'allium fistulosum'],
    'leek': ['leek', 'allium porrum'],
    'lemongrass': ['lemongrass', 'cymbopogon'],
    'cucumber': ['cucumber', 'cucumis sativus'],
    'cucumber small': ['cucumber', 'cucumis sativus'],
    'madras cucumber': ['madras cucumber', 'cucumber', 'cucumis sativus'],
    'yellow cucumber': ['yellow cucumber', 'cucumber'],
    'english cucumber': ['english cucumber', 'cucumber'],
    'kakdi cucumber': ['kakdi', 'cucumber', 'cucumis sativus'],
    'round gourd': ['round gourd', 'tinda', 'praan'],
    'sponge gourd': ['sponge gourd', 'luffa', 'luffa aegyptiaca'],
    'luffa': ['luffa', 'sponge gourd'],
    'long melon': ['long melon', 'cucumber', 'cucumis melo'],
    'green peppercorn': ['green peppercorn', 'piper nigrum'],
    'fresh turmeric': ['turmeric', 'curcuma longa'],
    'turmeric': ['turmeric', 'curcuma longa'],
    'red radish': ['radish', 'raphanus sativus'],
    'white radish': ['radish', 'mooli', 'raphanus sativus'],
    'yellow carrot': ['carrot', 'daucus carota'],
    'purple carrot': ['purple carrot', 'carrot', 'daucus carota'],
    'carrot': ['carrot', 'daucus carota'],
    'baby potato': ['potato', 'solanum tuberosum'],
    'new potato': ['potato', 'solanum tuberosum'],
    'potato': ['potato', 'solanum tuberosum'],
    'red onion': ['onion', 'allium cepa'],
    'white onion': ['onion', 'allium cepa'],
    'yellow onion': ['onion', 'allium cepa'],
    'onion': ['onion', 'allium cepa'],
    'spring onion': ['spring onion', 'scallion'],
    'roma tomato': ['roma tomato', 'plum tomato'],
    'green tomato': ['green tomato', 'tomato'],
    'heirloom tomato': ['heirloom tomato', 'tomato'],
    'cherry tomato': ['cherry tomato', 'tomato'],
    'tomato': ['tomato', 'solanum lycopersicum'],
    'long brinjal': ['brinjal', 'eggplant'],
    'round brinjal': ['brinjal', 'eggplant'],
    'white brinjal': ['brinjal', 'eggplant'],
    'green brinjal': ['brinjal', 'eggplant'],
    'thai eggplant': ['thai eggplant', 'eggplant', 'aubergine'],
    'green zucchini': ['zucchini', 'courgette'],
    'zucchini green': ['zucchini', 'courgette'],
    'zucchini yellow': ['zucchini', 'courgette'],
    'yellow squash': ['yellow squash', 'summer squash'],
    'butternut squash': ['butternut squash', 'butternut'],
    'red pumpkin': ['red pumpkin', 'pumpkin'],
    'spaghetti squash': ['spaghetti squash'],
    'pattypan squash': ['pattypan squash', 'scallop squash'],
    'pumpkin': ['pumpkin', 'cucurbita'],
    'bird eye chilli': ['bird eye chilli', 'bird chili', 'chilli'],
    'byadagi chilli fresh': ['byadagi chilli', 'chilli', 'chili'],
    'guntur chilli fresh': ['guntur chilli', 'chilli', 'chili'],
    'byadagi chilli': ['byadagi chilli', 'chilli'],
    'guntur chilli': ['guntur chilli', 'chilli'],
    'chilli - byadagi': ['chilli', 'chili pepper'],
    'chilli - guntur': ['chilli', 'chili pepper'],
    'chilli - kanthari': ['chilli', 'chili pepper'],
    'kanthari chilli': ['chilli', 'chili pepper'],
    'green chilli': ['green chilli', 'green chili', 'chilli'],
    'red chilli': ['red chilli', 'red chili', 'chilli'],
    'chilli': ['chilli', 'chili pepper', 'mirchi'],
    'jalapeño': ['jalapeño', 'jalapeno', 'capsicum'],
    'green peas': ['green peas', 'peas', 'pisum sativum'],
    'peas': ['peas', 'pisum sativum'],
    'french beans': ['green beans', 'french beans'],
    'beans - avarekalu': ['avarekalu', 'green peas', 'field beans'],
    'beans - mochai': ['mochai', 'field beans', 'horse gram'],
    'beans - cowpea': ['cowpea', 'lobia', 'field beans'],
    'beans - double beans': ['double beans', 'hyacinth beans'],
    'beans - butter beans': ['butter beans', 'lima beans'],
    'beans': ['beans', 'legumes'],
    'carrot - ooty': ['carrot', 'daucus carota'],
    'carrot - delhi red': ['carrot'],
    'sweet potato': ['sweet potato', 'ipomoea batatas'],
    'sweet potato - white': ['sweet potato'],
    'sweet potato - purple': ['purple sweet potato', 'sweet potato'],
    'yam': ['yam', 'dioscorea'],
    'yam - ratalu': ['elephant foot yam', 'yam'],
    'yam - elephant foot': ['elephant foot yam', 'amorphophallus'],
    'cauliflower': ['cauliflower', 'brassica oleracea'],
    'cauliflower - purple': ['purple cauliflower', 'cauliflower'],
    'cauliflower - romanesco': ['romanesco', 'cauliflower'],
    'broccoli': ['broccoli', 'brassica oleracea'],
    'kohlrabi': ['kohlrabi', 'brassica oleracea'],
    'cabbage': ['cabbage', 'brassica oleracea'],
    'red cabbage': ['red cabbage', 'brassica oleracea'],
    'cabbage - savoy': ['savoy cabbage', 'cabbage'],
    'cabbage - napa': ['napa cabbage', 'chinese cabbage'],
    'spinach': ['spinach', 'spinacia oleracea'],
    'kale': ['kale', 'brassica oleracea'],
    'celery': ['celery', 'apium graveolens'],
    'parsley': ['parsley', 'petroselinum'],
    'rosemary': ['rosemary', 'rosmarinus'],
    'thyme': ['thyme', 'thymus vulgaris'],
    'oregano fresh': ['oregano', 'origanum'],
    'asparagus': ['asparagus'],
    'artichoke': ['artichoke', 'cinara'],
    'fennel bulb': ['fennel bulb', 'fennel', 'foeniculum'],
    'shallots': ['shallots', 'allium cepa aggregatum'],
    'pearl onion': ['pearl onion', 'shallots', 'small onion'],
    'leek': ['leek', 'allium porrum'],
    'green garlic chives': ['garlic chives', 'allium tuberosum'],
    'garlic': ['garlic', 'allium sativum'],
    'ginger': ['ginger', 'zingiber officinale'],
    'lemongrass': ['lemongrass', 'cymbopogon'],
    'lemon': ['lemon', 'citrus limon'],
    'limes': ['limes', 'citrus'],
    'sweet orange': ['sweet orange', 'orange', 'citrus sinensis'],
    'orange': ['orange', 'citrus sinensis'],
    'grapes': ['grapes', 'vitis vinifera'],
    'black grapes': ['black grapes', 'grapes'],
    'green grapes': ['green grapes', 'grapes'],
    'red globe grapes': ['grapes', 'vitis vinifera'],
    'seedless grapes': ['grapes'],
    'thompson grapes': ['grapes'],
    'crimson grapes': ['grapes'],
    'muscat grapes': ['grapes', 'muscat'],
    'apple': ['apple', 'malus domestica'],
    'green apple': ['green apple', 'apple'],
    'red delicious apple': ['apple', 'red delicious'],
    'fuji apple': ['fuji apple', 'apple'],
    'gala apple': ['gala apple', 'apple'],
    'granny smith apple': ['granny smith apple', 'apple'],
    'washington apple': ['apple'],
    'kashmir apple': ['apple'],
    'banana': ['banana', 'musa'],
    'mango': ['mango', 'mangifera indica'],
    'alphonso mango': ['alphonso mango', 'mango', 'mangifera indica'],
    'badami mango': ['mango'],
    'totapuri mango': ['mango'],
    'banganapalli mango': ['mango'],
    'kesar mango': ['mango'],
    'mallika mango': ['mango'],
    'dasheri mango': ['mango'],
    'neelam mango': ['mango'],
    'sindhura mango': ['mango'],
    'raspuri mango': ['mango'],
    'imam pasand mango': ['mango'],
    'guava': ['guava', 'psidium guajava'],
    'orange': ['orange', 'citrus sinensis'],
    'pomegranate': ['pomegranate', 'punica granatum'],
    'watermelon': ['watermelon', 'citrullus lanatus'],
    'papaya': ['papaya', 'carica papaya'],
    'pineapple': ['pineapple', 'ananas comosus'],
    'queen pineapple': ['pineapple'],
    'mauritius pineapple': ['pineapple'],
    'golden pineapple': ['pineapple'],
    'jackfruit': ['jackfruit', 'artocarpus heterophyllus'],
    'custard apple': ['custard apple', 'annona squamosa'],
    'dragon fruit': ['dragon fruit', 'pitaya', 'hylocereus'],
    'pink dragon fruit': ['dragon fruit'],
    'white dragon fruit': ['dragon fruit'],
    'yellow dragon fruit': ['dragon fruit'],
    'kiwi': ['kiwi', 'actinidia'],
    'green kiwi': ['kiwi'],
    'gold kiwi': ['kiwi'],
    'strawberry': ['strawberry', 'fragaria'],
    'blueberry': ['blueberry', 'vaccinium'],
    'blackberry': ['blackberry', 'rubus'],
    'raspberry': ['raspberry', 'rubus idaeus'],
    'pear': ['pear', 'pyrus'],
    'peach': ['peach', 'prunus persica'],
    'kashmir peach': ['peach'],
    'white peach': ['peach'],
    'nectarine': ['nectarine', 'prunus persica'],
    'plum': ['plum', 'prunus domestica'],
    'black plum': ['plum'],
    'red plum': ['plum'],
    'green plum': ['plum'],
    'apricot': ['apricot', 'prunus armeniaca'],
    'cherry': ['cherry', 'prunus avium'],
    'avocado': ['avocado', 'persea americana'],
    'avocado hass': ['avocado', 'hass'],
    'lemon': ['lemon', 'citrus limon'],
    'meyer lemon': ['lemon'],
    'persian lime': ['lime', 'citrus'],
    'key lime': ['key lime', 'citrus aurantiifolia'],
    'kagzi lime': ['lime', 'citrus'],
    'sweet lime': ['sweet lime', 'mosambi'],
    'tamarind': ['tamarind', 'tamarindus indica'],
    'fig': ['fig', 'ficus carica'],
    'anjeer fresh': ['fig', 'ficus carica'],
    'anjeer dried': ['fig', 'ficus carica'],
    'dates': ['dates', 'phoenix dactylifera'],
    'fresh dates': ['dates', 'phoenix dactylifera'],
    'dry dates': ['dates'],
    'mulberry': ['mulberry', 'morus'],
    'litchi': ['litchi', 'lychee'],
    'longan': ['longan'],
    'rambutan': ['rambutan'],
    'mangosteen': ['mangosteen'],
    'pulasan': ['pulasan', 'nephelium'],
    'persimmon': ['persimmon', 'diospyros'],
    'star fruit': ['star fruit', 'carambola'],
    'sapota': ['sapota', 'chikoo', 'achras zapota'],
    'chikoo': ['chikoo', 'sapota'],
    'mosambi': ['sweet lime', 'mosambi'],
    'nashpati': ['pear', 'nashpati'],
    'kinnow': ['kinnow', 'mandarin'],
    'mandarin': ['mandarin', 'citrus reticulata'],
    'grapefruit': ['grapefruit', 'citrus'],
    'pomelo': ['pomelo', 'citrus maxima'],
    'guava': ['guava'],
    'root': ['root vegetables', 'root crops', 'vegetables'],
    'leafy greens': ['leafy vegetables', 'green leafy vegetables', 'spinach'],
    'gourd': ['gourd', 'bottle gourd', 'vegetables'],
    'vegetable': ['vegetables', 'produce'],
    'fruit': ['fruit', 'produce'],
})

# Last-token fallback: only trusted when the final word is a real produce term
# (e.g. "Red onion" -> "onion", "Alphonso mango" -> "mango").
PRODUCE_WORDS = {
    'onion', 'potato', 'tomato', 'chilli', 'chili', 'carrot', 'radish', 'beetroot',
    'turnip', 'yam', 'brinjal', 'eggplant', 'okra', 'melon', 'cucumber',
    'pumpkin', 'squash', 'cabbage', 'cauliflower', 'broccoli', 'lettuce', 'spinach',
    'kale', 'celery', 'leek', 'garlic', 'ginger', 'lemon', 'lime',
    'apple', 'banana', 'mango', 'grape', 'grapes', 'papaya', 'pineapple', 'guava',
    'pomegranate', 'watermelon', 'muskmelon', 'pear', 'peach', 'plum', 'cherry',
    'avocado', 'coconut', 'fig', 'jamun', 'amla', 'sapota', 'jackfruit',
    'litchi', 'lychee', 'rambutan', 'mangosteen', 'longan', 'kiwi', 'strawberry',
    'blueberry', 'raspberry', 'blackberry', 'corn', 'peas',
    'beans', 'chickpeas', 'sprouts', 'mushroom', 'capsicum', 'gourd',
}

PART_SUFFIXES = (' leaves', ' leaf', ' flowers', ' flower', ' stems', ' stem',
                 ' pods', ' pod', ' bulbs', ' bulb', ' sprouts', ' sprout',
                 ' roots', ' root', ' shoots', ' shoot')

# "Product - Variety" specifics worth querying verbatim (distinct produce or
# well-known cultivar); anything else falls back to the generic product name.
CURATED_SPECIFICS = (
    # Only unambiguous produce-type terms belong here — place names, person
    # names and generic adjectives ("Milky", "Napa", "Hybrid", "Jyoti") would
    # match unrelated Commons images and must fall back to the base product.
    'romanesco', 'shiitake', 'portobello', 'butterhead', 'romaine',
    'savoy', 'butternut', 'snow peas', 'sugar snap', 'edamame',
    'cowpea', 'mochai', 'avarekalu', 'butter beans', 'double beans',
    'field beans', 'cluster beans', 'french beans', 'broad beans',
    'hyacinth beans', 'winged beans', 'long beans', 'yardlong',
    'horse gram', 'moth bean', 'fenugreek', 'black chickpea', 'white chickpea',
    'bengal gram', 'green gram', 'moong', 'red lentil', 'green pea',
    'alfalfa', 'broccoli', 'wheatgrass', 'ash gourd', 'southekai',
    'hirekai', 'sorekai', 'kantola', 'tinda', 'parwal', 'padwal', 'kundru',
    'kohlrabi', 'turnip', 'drumstick', 'moringa', 'chayote', 'ivy gourd',
    'tindora', 'bottle gourd', 'bitter gourd', 'ridge gourd', 'snake gourd',
    'pointed gourd', 'teasel gourd', 'sponge gourd', 'round gourd',
    'elephant foot', 'sweet potato', 'cassava', 'arrowroot', 'colocasia',
    'taro', 'bell pepper', 'capsicum', 'brinjal', 'eggplant', 'chilli',
    'okra', 'pumpkin', 'squash', 'zucchini', 'cucumber', 'gourd', 'beans',
    'peas', 'lentil', 'sprout', 'lettuce', 'cabbage', 'cauliflower',
    'spinach', 'mushroom', 'kakdi', 'palak', 'basale',
)


def query_candidates(name_en):
    """Ordered, deduplicated Commons search queries for a catalogue name.

    Handles bilingual "English / native" names (only the English side is
    queried — native-script segments never match Commons), "Product -
    Variety" names (curated specifics first, then the generic product),
    leaf/stem/flower morphology ("Coriander leaves" -> "Coriander"),
    Indian produce aliases, and a produce-word last-token fallback.
    """
    seen, out = set(), []

    def add(q):
        q = ' '.join(str(q).split()).strip(' -/')
        if q and q.lower() not in seen:
            seen.add(q.lower())
            out.append(q)

    # Only the first "/" segment is the English/market name; later segments
    # are native-language glosses that cannot match Commons titles.
    seg = re.split(r'\s+/\s*', name_en)[0].strip()
    if not seg:
        return out

    bases = [seg]
    specific = None
    if ' - ' in seg:
        generic, spec = [p.strip() for p in seg.split(' - ', 1)]
        spec_low = spec.lower()
        if any(t in spec_low for t in CURATED_SPECIFICS):
            specific = spec
        bases = [specific, generic, seg] if specific else [generic, seg]
    for b in bases:
        if b is None:
            continue
        low = b.lower()
        for alias in ALIASES.get(low, []):
            add(alias)
        add(b)
        for suf in PART_SUFFIXES:
            if low.endswith(suf):
                add(b[:len(b) - len(suf)])
        toks = low.split()
        if len(toks) > 1 and toks[-1] in PRODUCE_WORDS:
            add(toks[-1])
        # chili/chilli cross-spelling doubles coverage for chilli names
        if 'chilli' in low:
            add(b.replace('chilli', 'chili').replace('Chilli', 'Chili'))
        elif 'chili' in low:
            add(b.replace('chili', 'chilli').replace('Chili', 'Chilli'))
    return out[:6]


FOOD_WORDS = ('fruit', 'vegetable', 'food', 'produce', 'plant', 'leaf', 'leaves')
BAD_TITLE_WORDS = ('cricket', 'cricketer', 'hashim', 'player', 'jersey', 'butterfly', 'moth', 'herbarium', 'specimen', 'cartoon', 'clipart', 'logo', 'diagram')


def commons_image_url(query):
    q = urllib.parse.urlencode({
        'action': 'query', 'format': 'json', 'origin': '*',
        'generator': 'search', 'gsrsearch': f'filetype:bitmap {query}',
        'gsrnamespace': '6', 'gsrlimit': '8',
        'prop': 'imageinfo', 'iiprop': 'url|mime', 'iiurlwidth': '400',
    })
    data = json.load(get_json('https://commons.wikimedia.org/w/api.php?' + q))
    pages = (data.get('query') or {}).get('pages') or {}
    cands = []
    for pg in pages.values():
        ii = (pg.get('imageinfo') or [{}])[0]
        if ii.get('mime') in ('image/jpeg', 'image/png') and ii.get('thumburl'):
            title = pg.get('title', '').lower()
            if any(b in title for b in BAD_TITLE_WORDS):
                continue
            tokens = [t for t in re.findall(r'[a-z]+', query.lower()) if len(t) > 2]
            score = (2 if query.lower() in title else 0) \
                    + sum(1 for t in tokens if t in title) \
                    + (1 if any(w in title for w in FOOD_WORDS) else 0)
            cands.append((score, ii['thumburl']))
    return max(cands)[1] if cands else None

def upload(pid, name, img_bytes, ctype):
    boundary = '----f2cb'
    body = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
            f'Content-Type: {ctype}\r\n\r\n').encode() + img_bytes + \
           f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="altText"\r\n\r\nproduct\r\n--{boundary}--\r\n'.encode()
    req = urllib.request.Request(f'{BASE}/admin/products/{pid}/images', data=body, method='POST',
        headers={'Authorization': f'Bearer {TOKEN}', 'Content-Type': f'multipart/form-data; boundary={boundary}'})
    return json.load(urllib.request.urlopen(req, timeout=60))

done = skipped = failed = 0
for i, p in enumerate(products):
    pid = p.get('id')
    sku = p.get('sku') or str(pid)
    name = p.get('name') or ''
    if not pid or not name:
        failed += 1; continue
    if state.get(sku) == 'ok':
        skipped += 1; continue
    try:
        url = None
        for query in query_candidates(name):
            url = commons_image_url(query)
            if url:
                break
        if not url:
            state[sku] = 'noimage'; failed += 1
        else:
            img = get_json(url).read()
            ctype = 'image/png' if url.lower().split('?')[0].endswith('.png') else 'image/jpeg'
            upload(pid, 'product.' + ('png' if ctype.endswith('png') else 'jpg'), img, ctype)
            state[sku] = 'ok'; done += 1
    except Exception as e:
        state[sku] = f'err:{type(e).__name__}'
        failed += 1
    if (i + 1) % 25 == 0:
        json.dump(state, open(STATE, 'w'))
        print(f'{i+1}/{len(products)} done={done} skip={skipped} fail={failed}', flush=True)
    time.sleep(1.2)

json.dump(state, open(STATE, 'w'))
print(f'FINISHED done={done} skipped={skipped} failed={failed}', flush=True)
