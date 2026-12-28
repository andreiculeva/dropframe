# How the city is made

`app/src/main/assets/models/city.bin` is Midtown Manhattan, taken from the [NYC 3D Building Model](https://data.cityofnewyork.us/d/tnru-abg2), which New York City's Office of Technology and Innovation publishes as open data. The files used here are the ones for each district that [GeoRocket](https://github.com/georocket/new-york-city-model-enhanced) offers. The data comes as is, without warranty, and the city remains its owner.

1. `parse.py da12.zip b.pkl` reads the CityGML of district 12.
2. `bake1.py` turns the city so that the avenues run along z, and draws a height map.
3. `bake4.py` makes one block of every roof, drops walls nobody can see, works out how much sky each corner sees, and writes `city.bin` and the map of the streets.
4. `tex.py` paints the facades, the roofs and the pattern of lit windows.

The scripts need numpy, OpenCV and mapbox_earcut. Paths at the top of each script point to a working folder.
