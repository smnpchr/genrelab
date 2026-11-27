function getItemDescriptionByLang(item, lang) {
    for (desc of item.descriptions) {
        if (desc.lang == lang) {
            return desc;
        }
    }
}

function selectEntities(item) {
    for (entity of item.entities) {
        document.getElementById('CB_' + entity).checked = true;
    }
}

function selectItem(items, entities) {
    let name = document.getElementById('itemSelector').value;
    let item = items.get(name);

    let elemDataItemName = document.getElementById('dataItemName');
    let elemDescDe = document.getElementById('desc_de');
    let elemDescEn = document.getElementById('desc_en');

    for (entity of item.entities) {
        document.getElementById('CB_' + entity).checked = false;
    }

    if (item == null) {
        elemDataItemName.value = "";
        elemDescDe.value = "";
        elemDescEn.value = "";
        return;
    }

    desc_de = getItemDescriptionByLang(item, 'de');
    desc_en = getItemDescriptionByLang(item, 'en');

    elemDataItemName.value = item.name;
    elemDescDe.value = (desc_de != null) ? desc_de.desc : "";
    elemDescEn.value = (desc_en != null) ? desc_en.desc : "";

    selectEntities(item);
}

function changeEntityImage(imageId, newPath) {
    document.getElementById(radioButtonId).src = newPath
}

function radioSelect(radioButtonId) {
    document.getElementById(radioButtonId).checked = true;
}

function loadProgress() {
    var buttons = document.querySelectorAll('button'), i;
    for (i = 0; i < buttons.length; ++i) {
        buttons[i].disabled = true;
    }
    document.body.style.cursor = 'wait';
}

function collapseTagPanel() {
    var tagPanel = document.getElementById("tagPanel");
    var tagClick = document.getElementById("tagClick");
    var tagCollapseNodes = document.getElementsByClassName("tagCollapseRoot"), i, j;
    var hidden = tagClick.innerText == "+";

    for (i = 0; i < tagCollapseNodes.length; ++i) {
        for (j = 0; j < tagCollapseNodes[i].children.length; ++j) {
            tagCollapseNodes[i].children[j].style.opacity = hidden ? 1 : 0;
        }
        tagCollapseNodes[i].style.opacity = hidden ? 1 : 0;
    }

    tagClick.innerText = hidden ? "Tags" : "+";
    tagPanel.style.width = hidden ? "180px" : "40px";
    tagPanel.style.height = hidden ? "231px" : "40px";
}

function openNav() {
  document.getElementById("mySideBar").style.width = "250px";
  document.getElementById("sideBarColl").style.marginLeft = "250px";
}

function closeNav() {
  document.getElementById("mySideBar").style.width = "0";
  document.getElementById("sideBarColl").style.marginLeft= "0";
}